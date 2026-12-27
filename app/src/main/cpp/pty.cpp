// Ponte JNI para um PTY (pseudo-terminal) real no Android.
// Cria o par master/slave com openpty(), faz fork+exec do shell
// dentro de uma sessao nova com o slave como terminal controlador
// (setsid + TIOCSCTTY) e expoe leitura/escrita/redimensionamento.
//
// Handles: o Java recebe um TOKEN unico (nao o fd cru). Assim, um
// restart que reutilize o mesmo numero de fd nunca confunde a thread
// leitora da sessao antiga com a nova.
#include <jni.h>
#include <pty.h>
#include <termios.h>
#include <sys/ioctl.h>
#include <sys/types.h>
#include <sys/wait.h>
#include <unistd.h>
#include <fcntl.h>
#include <signal.h>
#include <errno.h>
#include <string.h>
#include <stdlib.h>
#include <vector>
#include <string>
#include <map>
#include <mutex>

#ifndef TIOCSCTTY
#define TIOCSCTTY 0x540E
#endif

struct Entry {
    int fd;
    pid_t pid;
};

static std::map<int, Entry> g_entries;
static std::mutex g_mu;
static int g_nextToken = 1;

static bool lookup(int token, Entry &out) {
    std::lock_guard<std::mutex> lock(g_mu);
    auto it = g_entries.find(token);
    if (it == g_entries.end()) return false;
    out = it->second;
    return true;
}


#ifndef TIOCGPTN
#define TIOCGPTN 0x80045430
#endif
#ifndef TIOCSPTLCK
#define TIOCSPTLCK 0x40045431
#endif

// openpty() proprio usando /dev/ptmx: nao depende do simbolo openpty da
// bionic (indisponivel/irregular em alguns niveis de API). Padrao usado
// por terminais Android maduros (impl. manual de posix_openpt+unlockpt).
static int tb_openpty(int *masterOut, int *slaveOut, struct winsize *ws) {
    int master = open("/dev/ptmx", O_RDWR | O_NOCTTY | O_CLOEXEC);
    if (master < 0) return -1;
    int unlock = 0;
    if (ioctl(master, TIOCSPTLCK, &unlock) < 0) { close(master); return -1; }
    unsigned int ptyNum = 0;
    if (ioctl(master, TIOCGPTN, &ptyNum) < 0) { close(master); return -1; }
    char slavePath[64];
    snprintf(slavePath, sizeof(slavePath), "/dev/pts/%u", ptyNum);
    int slave = open(slavePath, O_RDWR | O_NOCTTY | O_CLOEXEC);
    if (slave < 0) { close(master); return -1; }
    if (ws != nullptr) ioctl(master, TIOCSWINSZ, ws);
    *masterOut = master;
    *slaveOut = slave;
    return 0;
}

static std::vector<std::string> toStrings(JNIEnv *env, jobjectArray arr) {
    std::vector<std::string> out;
    if (arr == nullptr) return out;
    jsize n = env->GetArrayLength(arr);
    out.reserve(n);
    for (jsize i = 0; i < n; i++) {
        jstring s = (jstring) env->GetObjectArrayElement(arr, i);
        if (s == nullptr) { out.emplace_back(""); continue; }
        const char *c = env->GetStringUTFChars(s, nullptr);
        out.emplace_back(c ? c : "");
        if (c) env->ReleaseStringUTFChars(s, c);
        env->DeleteLocalRef(s);
    }
    return out;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_termuxbuttons_app_terminal_NativePty_nativeCreate(
        JNIEnv *env, jclass clazz, jint cols, jint rows,
        jobjectArray argvArr, jobjectArray envpArr, jstring cwdStr) {
    (void) clazz;
    std::vector<std::string> argv = toStrings(env, argvArr);
    std::vector<std::string> envp = toStrings(env, envpArr);
    std::string cwd;
    if (cwdStr != nullptr) {
        const char *c = env->GetStringUTFChars(cwdStr, nullptr);
        if (c) { cwd = c; env->ReleaseStringUTFChars(cwdStr, c); }
    }
    if (argv.empty() || argv[0].empty()) return -1;

    int master = -1, slave = -1;
    struct winsize ws;
    memset(&ws, 0, sizeof(ws));
    ws.ws_col = (unsigned short) (cols > 0 ? cols : 80);
    ws.ws_row = (unsigned short) (rows > 0 ? rows : 24);
    if (tb_openpty(&master, &slave, &ws) != 0) return -1;

    // Termios saneado no slave: modo canonico + echo (o shell ajusta depois).
    struct termios tio;
    if (tcgetattr(slave, &tio) == 0) {
        tio.c_lflag |= (ICANON | ECHO | ISIG | IEXTEN);
        tio.c_iflag |= (ICRNL | BRKINT | ISTRIP);
        tio.c_oflag |= (OPOST | ONLCR);
        tio.c_cflag |= (CS8 | CREAD);
        tio.c_cc[VMIN] = 1;
        tio.c_cc[VTIME] = 0;
        tcsetattr(slave, TCSANOW, &tio);
    }

    pid_t pid = fork();
    if (pid < 0) {
        close(master);
        close(slave);
        return -1;
    }
    if (pid == 0) {
        // --- filho: nova sessao, slave vira tty controlador ---
        close(master);
        setsid();
        ioctl(slave, TIOCSCTTY, 0);
        dup2(slave, STDIN_FILENO);
        dup2(slave, STDOUT_FILENO);
        dup2(slave, STDERR_FILENO);
        if (slave > 2) close(slave);

        struct winsize ws2;
        memset(&ws2, 0, sizeof(ws2));
        ws2.ws_col = (unsigned short) (cols > 0 ? cols : 80);
        ws2.ws_row = (unsigned short) (rows > 0 ? rows : 24);
        ioctl(STDIN_FILENO, TIOCSWINSZ, &ws2);

        signal(SIGPIPE, SIG_DFL);
        signal(SIGHUP, SIG_DFL);
        signal(SIGINT, SIG_DFL);
        signal(SIGQUIT, SIG_DFL);
        signal(SIGTSTP, SIG_DFL);
        signal(SIGTTIN, SIG_DFL);
        signal(SIGTTOU, SIG_DFL);

        if (!cwd.empty()) {
            if (chdir(cwd.c_str()) != 0) {
                // mantem o diretorio atual se o cwd nao existir
            }
        }

        std::vector<char *> cargv;
        std::vector<char *> cenvp;
        for (auto &s : argv) cargv.push_back(const_cast<char *>(s.c_str()));
        cargv.push_back(nullptr);
        for (auto &s : envp) cenvp.push_back(const_cast<char *>(s.c_str()));
        cenvp.push_back(nullptr);

        execve(argv[0].c_str(), cargv.data(), cenvp.data());
        _exit(127);
    }

    // --- pai ---
    close(slave);
    int flags = fcntl(master, F_GETFD, 0);
    if (flags >= 0) fcntl(master, F_SETFD, flags | FD_CLOEXEC);

    int token;
    {
        std::lock_guard<std::mutex> lock(g_mu);
        token = g_nextToken++;
        if (g_nextToken <= 0) g_nextToken = 1; // overflow apos ~68 anos de sessoes
        g_entries[token] = Entry{master, pid};
    }
    return token;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_termuxbuttons_app_terminal_NativePty_nativeWrite(
        JNIEnv *env, jclass clazz, jint token, jbyteArray data) {
    (void) clazz;
    if (token < 0 || data == nullptr) return -1;
    Entry e;
    if (!lookup(token, e)) return -1;
    jsize len = env->GetArrayLength(data);
    if (len <= 0) return 0;
    std::vector<char> buf(len);
    env->GetByteArrayRegion(data, 0, len, reinterpret_cast<jbyte *>(buf.data()));
    ssize_t total = 0;
    while (total < len) {
        ssize_t n = write(e.fd, buf.data() + total, len - total);
        if (n > 0) { total += n; continue; }
        if (n < 0 && errno == EINTR) continue;
        break;
    }
    return (jint) total;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_termuxbuttons_app_terminal_NativePty_nativeRead(
        JNIEnv *env, jclass clazz, jint token, jbyteArray buffer) {
    (void) clazz;
    if (token < 0 || buffer == nullptr) return -1;
    Entry e;
    if (!lookup(token, e)) return -1;
    jsize cap = env->GetArrayLength(buffer);
    if (cap <= 0) return 0;
    std::vector<char> buf(cap);
    ssize_t n;
    do {
        n = read(e.fd, buf.data(), cap);
    } while (n < 0 && errno == EINTR);
    if (n > 0) {
        env->SetByteArrayRegion(buffer, 0, n, reinterpret_cast<jbyte *>(buf.data()));
    }
    return (jint) n;
}

extern "C" JNIEXPORT void JNICALL
Java_com_termuxbuttons_app_terminal_NativePty_nativeResize(
        JNIEnv *env, jclass clazz, jint token, jint cols, jint rows) {
    (void) env; (void) clazz;
    if (token < 0) return;
    Entry e;
    if (!lookup(token, e)) return;
    struct winsize ws;
    memset(&ws, 0, sizeof(ws));
    ws.ws_col = (unsigned short) (cols > 0 ? cols : 80);
    ws.ws_row = (unsigned short) (rows > 0 ? rows : 24);
    ioctl(e.fd, TIOCSWINSZ, &ws);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_termuxbuttons_app_terminal_NativePty_nativeWait(
        JNIEnv *env, jclass clazz, jint token) {
    (void) env; (void) clazz;
    Entry e;
    if (!lookup(token, e)) return -1; // sessao ja encerrada por close()
    int status = 0;
    pid_t r;
    do {
        r = waitpid(e.pid, &status, 0);
    } while (r < 0 && errno == EINTR);
    {
        std::lock_guard<std::mutex> lock(g_mu);
        g_entries.erase(token);
    }
    if (r < 0) return -1;
    if (WIFEXITED(status)) return WEXITSTATUS(status);
    if (WIFSIGNALED(status)) return 128 + WTERMSIG(status);
    return status;
}

extern "C" JNIEXPORT void JNICALL
Java_com_termuxbuttons_app_terminal_NativePty_nativeClose(
        JNIEnv *env, jclass clazz, jint token) {
    (void) env; (void) clazz;
    if (token < 0) return;
    Entry e;
    {
        std::lock_guard<std::mutex> lock(g_mu);
        auto it = g_entries.find(token);
        if (it == g_entries.end()) return; // token velho: nao toca em nada
        e = it->second;
        g_entries.erase(it);
    }
    // SIGHUP no master ja derruba a sessao; reforca com SIGTERM no filho.
    if (e.pid > 0) {
        kill(e.pid, SIGHUP);
        kill(e.pid, SIGTERM);
    }
    close(e.fd);
    if (e.pid > 0) {
        // colhe o filho sem bloquear para sempre
        int status = 0;
        pid_t r = waitpid(e.pid, &status, WNOHANG);
        if (r == 0) {
            kill(e.pid, SIGKILL);
            waitpid(e.pid, &status, 0);
        }
    }
}

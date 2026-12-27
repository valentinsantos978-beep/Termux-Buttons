# Termux Buttons

Um clone do Termux refeito do zero, em Kotlin + Jetpack Compose (Material 3 Expressive),
com **3 abas**: **Terminal**, **Arquivos** (estilo ZArchiver) e **Botões** programáveis.

-  **APK completo e instalável** — baixa em _Releases_ (`TermuxButtons.apk`) ou
  no artefato da aba _Actions_ do GitHub.
-  **Mini-distro Linux embutida** — BusyBox estático (sh + coreutils) já dentro
  do APK, instalado na primeira abertura. Nada de shell de brinquedo: é um
  **PTY real** (JNI com `openpty` + `setsid` + `TIOCSCTTY`), então funcionam
  `vi`/`top`/redirecionamentos/sinais (Ctrl+C de verdade) como num Linux de verdade.
-  Pede permissões de arquivos (mídia, todos os arquivos, pasta via SAF),
  notificações e otimização de bateria numa folha inicial, com status visível.

## As 3 abas

### 1. Terminal
- Emulador VT próprio (cores 16/256/RGB, cursor, tela alternativa, scrollback,
  títulos, bracketed paste — o suficiente para shell, `vi`, `top`, etc.).
- Barra de teclas extras: `esc`, `tab`, Ctrl/Alt fixos (grudados), setas,
  PgUp/PgDn, `| / ~ - _ $`… e um **Ctrl+C** rápido.
- Arraste para rolar o histórico, **pinça** muda o tamanho da fonte,
  **segure e arraste** para selecionar texto e copiar.
- Botões de reiniciar sessão, limpar tela, colar da área de transferência e
  abrir o teclado. Se o shell morrer, um cartão oferece outro terminal.

### 2. Arquivos (explorador estilo ZArchiver)
- Acessos rápidos (HOME, Interno/`/sdcard`, Downloads, Documentos, Imagens,
  Vídeos, Áudio) + navegação por **breadcrumbs** clicáveis, busca na pasta,
  ordenação (nome/tamanho/data/tipo), lista ou grade, arquivos ocultos.
- Seleção múltipla (segurar um item) com barra de ações:
  **Copiar caminho**, Copiar, **Recortar**, **Colar** (com diálogo de conflito:
  sobrescrever tudo ou renomear com `(1)`, `(2)`…), Renomear, Compartilhar,
  Compactar em `.zip`, Propriedades (tamanho total, permissões) e Excluir.
- Menu de cada item: Abrir, **Abrir no terminal** (`cd` para pastas, `vi` para
  arquivos), copiar caminho/nome, extrair `.zip`/`.tar.gz` aqui, etc.
- Operações longas mostram progresso e podem ser canceladas.

### 3. Botões (organizados em pastas)
- Grade de botões personalizados (nome, comando, ícone Material e cor) persistidos no aparelho.
- **Pastas**: organize tudo em pastas (chips no topo da aba) — crie, renomeie, exclua e mova botões entre pastas pelo menu. A FAB cria o botão já dentro da pasta selecionada.
- **Toque → troca para o Terminal e executa o comando na hora**
  (com ou sem Enter final; opcionalmente pedindo confirmação antes).
- Segurar (ou toque no ⋮) abre o menu: executar, editar, duplicar, copiar comando, excluir.
- Importar/exportar todos os botões como JSON (área de transferência),
  restaurar os padrões ou apagar tudo. Já vem com 10 botões úteis.

## A mini-distro

```
files/usr/    PREFIX  -> bin/busybox + links de todos os applets (ls, cp, vi, wget...)
files/home/   HOME    -> seus arquivos (alias ll, cls, PS1 colorido, banner)
files/tmp/    TMPDIR
```

- Shell padrão: **BusyBox `sh` interativo** (`PATH=$PREFIX/bin:/system/bin`).
  Se a instalação falhar por algum motivo, o app cai para o `/system/bin/sh`.
- Gerenciador de pacotes próprio dentro do terminal:

```sh
pkg help                      # ajuda
pkg update                    # relinka a base (BusyBox)
pkg install busybox           # reinstala o sistema
pkg install <url> [nome]      # baixa um binário estático para $PREFIX/bin
pkg remove <programa>
pkg list / pkg info
```

- Extras na tela de configurações: cor dinâmica Material You, teclas extras,
  WakeLock opcional e **reinstalar a mini-distro** (mantém a HOME).

## Compilando

Requisitos: JDK 17, Android SDK 35, build-tools 35.0.0, NDK 26.3 e CMake 3.22.1.

```bash
./gradlew assembleDebug   # APK de debug em app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease # release (requer assinatura)
```

O GitHub Actions (`.github/workflows/build-apk.yml`) faz exatamente isso a cada
push e publica o APK como artefato — é assim que o `TermuxButtons.apk` da
página de Releases é gerado.

## Estrutura do projeto

| Caminho | O que é |
|---|---|
| `app/src/main/java/.../terminal/TerminalEmulator.kt` | Emulador VT (parser ANSI/OSC/CSI, scrollback, alt screen) |
| `app/src/main/java/.../terminal/TerminalView.kt` | Desenho + IME/teclado/gestos (pinça, seleção, rolagem) |
| `app/src/main/java/.../terminal/ShellSession.kt` | Dono do PTY: thread de leitura, restart, `sendCommand` |
| `app/src/main/java/.../terminal/DistroManager.kt` | Instala BusyBox, links, `pkg` e perfil na primeira abertura |
| `app/src/main/cpp/pty.cpp` | JNI: `openpty` + fork/exec do shell em sessão própria |
| `app/src/main/java/.../files/` | Explorador + operações (copiar/mover/zip/tar) |
| `app/src/main/java/.../buttons/` | Aba Botões + persistência JSON |
| `app/src/main/assets/busybox/<abi>/busybox` | BusyBox estático por arquitetura (GPLv2, meefik/busybox) |
| `app/src/main/assets/scripts/` | `pkg.sh` e o perfil interativo |
| `THIRD_PARTY_LICENSES/` | Licença do BusyBox |

## Licenças

- Código do app: MIT (use e modifique à vontade).
- BusyBox: GPLv2 — binários de <https://github.com/meefik/busybox>, licença em
  `THIRD_PARTY_LICENSES/BusyBox-LICENSE.txt`. Em caso de redistribuição,
  mantenha os créditos/licença.

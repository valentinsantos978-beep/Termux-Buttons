#!/system/bin/sh
# pkg - gerenciador de pacotes da mini-distro Termux Buttons (base BusyBox)
PREFIX="__PREFIX__"
B="$PREFIX/bin/busybox"

case "$1" in
update)
    echo "[pkg] Atualizando a mini-distro..."
    "$B" --install -s "$PREFIX/bin"
    echo "[pkg] Mini-distro atualizada com sucesso."
    ;;
install|add)
    if [ -z "$2" ]; then
        echo "Uso: pkg install <url> [nome]" >&2
        echo "     pkg install busybox" >&2
        exit 1
    fi
    case "$2" in
    busybox|base|sistema)
        "$B" --install -s "$PREFIX/bin"
        echo "[pkg] BusyBox instalado (todos os applets relincados)."
        ;;
    http://*|https://*)
        nome="$3"
        if [ -z "$nome" ]; then
            nome=$(printf %s "$2" | sed 's/?.*$//' | sed 's#.*/##')
        fi
        [ -z "$nome" ] && nome="download"
        echo "[pkg] Baixando $2"
        echo "[pkg] Destino: $PREFIX/bin/$nome"
        if wget -O "$PREFIX/bin/$nome" "$2"; then
            chmod +x "$PREFIX/bin/$nome"
            echo "[pkg] Instalado: $nome"
        else
            echo "[pkg] Falha no download de $2" >&2
            exit 1
        fi
        ;;
    *)
        echo "[pkg] Pacote '$2' nao esta no repositorio local." >&2
        echo "[pkg] A base e o BusyBox estatico (sh + coreutils completos)." >&2
        echo "[pkg] Dica: pkg install <url-de-binario> [nome]" >&2
        exit 1
        ;;
    esac
    ;;
info)
    echo "Termux Buttons - mini-distro Linux (BusyBox)"
    "$B" 2>&1 | head -n 4
    echo "PREFIX=$PREFIX"
    echo "HOME=$HOME"
    echo "Arquitetura: $(uname -m)"
    ;;
list)
    ls -1 "$PREFIX/bin"
    ;;
remove|rm)
    if [ -z "$2" ]; then echo "Uso: pkg remove <programa>" >&2; exit 1; fi
    rm -f "$PREFIX/bin/$2"
    echo "[pkg] Removido: $2"
    ;;
help|"")
    cat <<'EOF'
Uso: pkg <comando>

  pkg update                 Atualiza os links da mini-distro
  pkg install busybox        Reinstala a base do sistema (BusyBox)
  pkg install <url> [nome]   Baixa um binario para $PREFIX/bin
  pkg remove <programa>      Remove um programa instalado
  pkg list                   Lista os programas disponiveis
  pkg info                   Informacoes desta distro

Exemplos:
  pkg install https://exemplo.com/meu-programa
  ls -la ~ ; df -h ; vi arquivo.txt
EOF
    ;;
*)
    echo "pkg: comando desconhecido: $1 (use pkg help)" >&2
    exit 1
    ;;
esac

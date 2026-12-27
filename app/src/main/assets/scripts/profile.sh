# Termux Buttons - perfil interativo da mini-distro (BusyBox sh / ash)
export PATH="__PREFIX__/bin:$PATH"
export LANG=C.UTF-8
export LC_ALL=C.UTF-8

alias ll='ls -la'
alias la='ls -A'
alias l='ls -CF'
alias cls='clear'
alias ..='cd ..'
alias ...='cd ../..'

PS1='\e[01;32muser@termux-buttons\e[00m:\e[01;34m\w\e[00m\$ '

if [ -z "$TB_BANNER_SHOWN" ]; then
    export TB_BANNER_SHOWN=1
    printf '\033[01;32mTermux Buttons\033[00m\n'
    printf '\033[00m'
    echo " Mini-distro Linux (BusyBox) pronta - v1.1.0"
    echo " Digite  pkg help  para gerenciar programas. Explore a aba Arquivos!"
    echo
fi

#!/usr/bin/env bash
#
# Install the toolchain used by the universal application rules.
#
# Supported hosts: Debian and Ubuntu. Run as root or with sudo access.
# The script is idempotent: it installs only missing packages.
#
# Usage:
#   tools/install-toolchain.sh [--base] [--dev] [--linux-rtm]
#                              [--windows] [--all] [--check] [--dry-run]
#
# Defaults to --base --dev.
set -euo pipefail

BASE_PACKAGES=(zip)
DEV_PACKAGES=(file shellcheck)
LINUX_RTM_PACKAGES=(
  rpm
  rpmlint
  lintian
  patchelf
  zstd
  fakeroot
  dpkg-dev
  flatpak
  flatpak-builder
  appstream
  desktop-file-utils
  libglib2.0-bin
)
WINDOWS_PACKAGES=(msitools osslsigncode)

packages=()
want_linux_rtm=0

die() {
  printf 'install-toolchain: %s\n' "$*" >&2
  exit 1
}

usage() {
  sed -n '2,18p' "$0" | sed 's/^# \{0,1\}//'
}

as_root() {
  if [[ ${EUID} -eq 0 ]]; then
    "$@"
  else
    sudo "$@"
  fi
}

is_installed() {
  local status
  status="$(dpkg-query -W -f='${Status}' "$1" 2>/dev/null || true)"
  [[ ${status} == *"install ok installed"* ]]
}

select_groups() {
  local base=0 dev=0 linux_rtm=0 windows=0 explicit=0
  local arg
  for arg in "$@"; do
    case "${arg}" in
      --base) base=1; explicit=1 ;;
      --dev) dev=1; explicit=1 ;;
      --linux-rtm) linux_rtm=1; explicit=1 ;;
      --windows) windows=1; explicit=1 ;;
      --all) base=1; dev=1; linux_rtm=1; windows=1; explicit=1 ;;
      *) die "unknown option: ${arg}" ;;
    esac
  done
  if ((explicit == 0)); then
    base=1
    dev=1
  fi
  packages=()
  if ((base)); then packages+=("${BASE_PACKAGES[@]}"); fi
  if ((dev)); then packages+=("${DEV_PACKAGES[@]}"); fi
  if ((linux_rtm)); then packages+=("${LINUX_RTM_PACKAGES[@]}"); fi
  if ((windows)); then packages+=("${WINDOWS_PACKAGES[@]}"); fi
  want_linux_rtm=${linux_rtm}
}

main() {
  local check=0 dry_run=0
  local groups=()

  while (($# > 0)); do
    case "$1" in
      --check) check=1 ;;
      --dry-run) dry_run=1 ;;
      -h | --help) usage; exit 0 ;;
      --base | --dev | --linux-rtm | --windows | --all) groups+=("$1") ;;
      *) die "unknown option: $1" ;;
    esac
    shift
  done

  if ((${#groups[@]} > 0)); then
    select_groups "${groups[@]}"
  else
    select_groups
  fi

  [[ -r /etc/os-release ]] || die "cannot read /etc/os-release"
  # shellcheck disable=SC1091
  . /etc/os-release
  case "${ID:-}" in
    debian | ubuntu) ;;
    *) die "unsupported host: ${ID:-unknown} (expected Debian or Ubuntu)" ;;
  esac

  command -v apt-get >/dev/null 2>&1 || die "apt-get not found"
  command -v dpkg-query >/dev/null 2>&1 || die "dpkg-query not found"

  local missing=()
  local pkg
  for pkg in "${packages[@]}"; do
    if ! is_installed "${pkg}"; then
      missing+=("${pkg}")
    fi
  done

  if ((${#missing[@]} == 0)); then
    printf 'All requested packages are already installed:\n'
    printf '  %s\n' "${packages[*]}"
    exit 0
  fi

  printf 'Missing packages (%d):\n' "${#missing[@]}"
  printf '  %s\n' "${missing[*]}"

  if ((check)); then
    exit 1
  fi

  if ((dry_run)); then
    printf '\nDry run. Command:\n'
    printf '  apt-get update\n'
    printf '  DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends %s\n' \
      "${missing[*]}"
    exit 0
  fi

  as_root apt-get update
  as_root env DEBIAN_FRONTEND=noninteractive \
    apt-get install -y --no-install-recommends "${missing[@]}"

  printf '\nInstalled versions:\n'
  dpkg-query -W -f='  ${Package} ${Version}\n' "${missing[@]}"

  if ((want_linux_rtm)); then
    if ! unshare -Ur true >/dev/null 2>&1; then
      printf '\nWarning: user namespaces are blocked. flatpak-builder will not work\n' >&2
      printf 'in this container. Build Flatpak on a Debian host or in CI.\n' >&2
    fi
  fi

  printf '\nDone. Re-run the preflight from Environment.md.\n'
}

main "$@"

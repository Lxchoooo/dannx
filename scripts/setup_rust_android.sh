#!/usr/bin/env bash
set -euo pipefail

declare -A abi_targets=(
    [arm64-v8a]="aarch64-linux-android"
    [armeabi-v7a]="armv7-linux-androideabi"
    [x86_64]="x86_64-linux-android"
    [x86]="i686-linux-android"
)
read -r -a abi_list <<< "${RUST_ANDROID_ABIS:-arm64-v8a armeabi-v7a x86_64 x86}"
targets=()
for abi in "${abi_list[@]}"; do
    target="${abi_targets[$abi]:-}"
    if [[ -z "$target" ]]; then
        echo "ABI no soportada: $abi" >&2
        exit 1
    fi
    targets+=("$target")
done

if ! command -v rustup >/dev/null 2>&1; then
    echo "Se requiere rustup para instalar los targets de Android." >&2
    exit 1
fi

rustup target add "${targets[@]}"

find_ndk() {
    local candidate
    local found=""
    local sdk
    local -a ndks=()

    for candidate in "${ANDROID_NDK_HOME:-}" "${ANDROID_NDK_ROOT:-}"; do
        if [[ -n "$candidate" && -d "$candidate/toolchains/llvm/prebuilt" ]]; then
            printf '%s\n' "$candidate"
            return 0
        fi
    done

    sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
    if [[ -n "$sdk" && -d "$sdk/ndk" ]]; then
        shopt -s nullglob
        ndks=("$sdk"/ndk/*)
        shopt -u nullglob
        if (( ${#ndks[@]} > 0 )); then
            for candidate in "${ndks[@]}"; do
                if [[ -d "$candidate/toolchains/llvm/prebuilt" ]]; then
                    found="$candidate"
                fi
            done
        fi
    fi
    if [[ -n "$found" ]]; then
        printf '%s\n' "$found"
        return 0
    fi
    return 1
}

ndk="$(find_ndk || true)"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
sdkmanager="$sdk/cmdline-tools/latest/bin/sdkmanager"

if [[ -z "$ndk" && -n "$sdk" && -x "$sdkmanager" ]]; then
    ndk_version="27.0.12077973"
    if ! { yes || true; } | "$sdkmanager" \
        --sdk_root="$sdk" \
        --install "ndk;$ndk_version" >/dev/null; then
        echo "sdkmanager no pudo instalar el NDK $ndk_version; se buscará uno existente." >&2
    fi
    ndk="$(find_ndk || true)"
fi

if [[ -z "$ndk" ]]; then
    echo "No se encontró el Android NDK. Instalá uno con sdkmanager o definí ANDROID_NDK_HOME." >&2
    exit 1
fi

if [[ -n "${GITHUB_ENV:-}" ]]; then
    printf 'ANDROID_NDK_HOME=%s\n' "$ndk" >> "$GITHUB_ENV"
fi
echo "Android NDK: $ndk"

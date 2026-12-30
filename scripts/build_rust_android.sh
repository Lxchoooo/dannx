#!/usr/bin/env bash
set -euo pipefail

output_dir="${1:?Uso: scripts/build_rust_android.sh <directorio-de-salida>}"
root_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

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
if [[ -z "$ndk" ]]; then
    echo "No se encontró el Android NDK. Definí ANDROID_NDK_HOME o instalá un NDK en \$ANDROID_HOME/ndk." >&2
    exit 1
fi

case "$(uname -s)" in
    Linux) host_tag="linux-x86_64" ;;
    Darwin) host_tag="darwin-x86_64" ;;
    *)
        echo "Plataforma no soportada para compilar el núcleo Rust: $(uname -s)." >&2
        exit 1
        ;;
esac

toolchain_dir="$ndk/toolchains/llvm/prebuilt/$host_tag/bin"
if [[ ! -d "$toolchain_dir" ]]; then
    echo "El NDK no trae el toolchain esperado: $toolchain_dir" >&2
    exit 1
fi

api=29
manifest="$root_dir/rust/Cargo.toml"
rustflags="${RUSTFLAGS:-}"
if [[ -n "$rustflags" ]]; then
    rustflags+=" "
fi
rustflags+="-C link-arg=-Wl,-z,max-page-size=16384"

rm -rf "$output_dir"
mkdir -p "$output_dir"

declare -A abi_targets=(
    [arm64-v8a]="aarch64-linux-android aarch64-linux-android${api}-clang"
    [armeabi-v7a]="armv7-linux-androideabi armv7a-linux-androideabi${api}-clang"
    [x86_64]="x86_64-linux-android x86_64-linux-android${api}-clang"
    [x86]="i686-linux-android i686-linux-android${api}-clang"
)
read -r -a abi_list <<< "${RUST_ANDROID_ABIS:-arm64-v8a armeabi-v7a x86_64 x86}"
if (( ${#abi_list[@]} == 0 )); then
    echo "RUST_ANDROID_ABIS no puede estar vacío." >&2
    exit 1
fi

build_abi() {
    local abi="$1"
    local target="$2"
    local compiler_name="$3"
    local compiler="$toolchain_dir/$compiler_name"
    local env_target="${target//-/_}"
    local upper
    # Un target-dir por ABI: Cargo bloquea el directorio de build, así que
    # compartirlo serializaría las compilaciones en paralelo.
    local target_dir="$root_dir/rust/target/$abi"
    upper="$(printf '%s' "$target" | tr '[:lower:]-' '[:upper:]_')"

    if [[ ! -x "$compiler" ]]; then
        echo "No se encontró el compilador del NDK: $compiler" >&2
        exit 1
    fi

    env \
        "CC_${env_target}=$compiler" \
        "AR_${env_target}=$toolchain_dir/llvm-ar" \
        "CARGO_TARGET_${upper}_LINKER=$compiler" \
        "CARGO_TARGET_${upper}_RUSTFLAGS=$rustflags" \
        cargo build --manifest-path "$manifest" --release --locked \
            --target-dir "$target_dir" --target "$target"

    mkdir -p "$output_dir/$abi"
    cp "$target_dir/$target/release/libdannx_core.so" "$output_dir/$abi/"
}

# Las ABIs son independientes: compilarlas en paralelo reduce el tiempo de
# pared a la del target más lento en vez de sumar las cuatro compilaciones.
pids=()
for abi in "${abi_list[@]}"; do
    spec="${abi_targets[$abi]:-}"
    if [[ -z "$spec" ]]; then
        echo "ABI no soportada: $abi" >&2
        exit 1
    fi
    target="${spec%% *}"
    compiler_name="${spec#* }"
    build_abi "$abi" "$target" "$compiler_name" &
    pids+=("$!")
done

failed=0
for pid in "${pids[@]}"; do
    if ! wait "$pid"; then
        failed=1
    fi
done
if (( failed )); then
    echo "Falló la compilación de alguna ABI de Rust." >&2
    exit 1
fi

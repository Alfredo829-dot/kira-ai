#!/bin/bash
# build.sh <abi>  -> out/<abi>/libkiralm.so   (NDK r27, sin Gradle)
set -euo pipefail
cd "$(dirname "$0")"; ABI=${1:-arm64-v8a}
NDK=/workspace/panel-cel/toolchain/sdk/ndk/27.2.12479018
export PATH=$PWD/venv/bin:$PATH
export NDK_HOME=$NDK; if [ $ABI = arm64-v8a ]; then export NDK_TRIPLE=aarch64-linux-android NDK_CPU=aarch64; else export NDK_TRIPLE=x86_64-linux-android NDK_CPU=x86_64; fi
cmake -S . -B build-$ABI -G Ninja -DCMAKE_TOOLCHAIN_FILE=$PWD/toolchain.cmake -DANDROID_ABI=$ABI -DCMAKE_BUILD_TYPE=Release > build-$ABI.log 2>&1 || { tail -30 build-$ABI.log; exit 1; }
ninja -C build-$ABI kiralm >> build-$ABI.log 2>&1 || { tail -40 build-$ABI.log; exit 1; }
mkdir -p out/$ABI; cp build-$ABI/libkiralm.so out/$ABI/; $NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip -s out/$ABI/libkiralm.so; ls -la out/$ABI

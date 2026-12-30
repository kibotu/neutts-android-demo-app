FROM ubuntu:24.04

ENV DEBIAN_FRONTEND=noninteractive
ENV LANG=C.UTF-8 LC_ALL=C.UTF-8

# Toolchain for runtime/scripts/build_android.sh: C/C++, cmake, ninja, a JDK for the
# AAR's Java, python3/zip to pack it, and the host cc/c++ the ICU build needs.
RUN apt-get update && apt-get install -y --no-install-recommends \
        build-essential \
        cmake \
        ninja-build \
        openjdk-17-jdk-headless \
        python3 \
        zip unzip \
        curl ca-certificates \
        file git dos2unix \
        pkg-config perl gawk diffutils \
        xz-utils \
    && rm -rf /var/lib/apt/lists/*

# Linux NDK r28: build_android.sh requires r28 or newer for Google Play's 16 KB pages.
RUN curl -fsSL -o /tmp/ndk.zip https://dl.google.com/android/repository/android-ndk-r28c-linux.zip \
 && unzip -q /tmp/ndk.zip -d /opt \
 && rm /tmp/ndk.zip \
 && ln -sfn "$(find /opt -maxdepth 1 -type d -name 'android-ndk-*' | head -n1)" /opt/android-ndk

ENV ANDROID_NDK=/opt/android-ndk
ENV CC=gcc CXX=g++

WORKDIR /work
CMD ["/bin/bash"]
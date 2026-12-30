@echo off
rem Installs the SDK components the app's native build needs: NDK r28 (matches the
rem AAR's toolchain) and CMake (for externalNativeBuild). Quoted so cmd does not
rem split the package ids on the semicolon.
echo y | call "D:\Android\sdk\cmdline-tools\latest\bin\sdkmanager.bat" --sdk_root="D:\Android\sdk" "ndk;28.2.13676358" "cmake;3.31.1"
#!/usr/bin/env bash
# ✦ Arch-Magic — correr un programa con la GPU, por Turnip y Zink
#
# Uso:  ./con-turnip.sh vkcube                  Vulkan, directo a Turnip
#       ./con-turnip.sh glxgears                OpenGL, por Zink (que lo pasa a Vulkan)
#       ./con-turnip.sh vulkaninfo --summary
#
# Usa lo que compiló turnip.sh en TURNIP_DIR (~/turnip), sin instalar nada en
# el sistema. Las ventanas van a Termux:X11: tiene que estar prendido antes de
# entrar a Arch (si no, arch.sh no comparte su socket).

T="${TURNIP_DIR:-$HOME/turnip}"
export LD_LIBRARY_PATH="$T/instalado/lib:$T/deps/usr/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
export VK_DRIVER_FILES="$T/instalado/share/vulkan/icd.d/freedreno_icd.aarch64.json"
export PATH="$T/deps/usr/bin:$PATH"
export DISPLAY="${DISPLAY:-:0}"
export GALLIUM_DRIVER=zink
export MESA_LOADER_DRIVER_OVERRIDE=zink
# Termux:X11 tiene DRI3 pero sin "multibuffer": GLX con Zink se niega a
# arrancar salvo con LIBGL_KOPPER_DRI2. Y la vía DRI3 de Turnip ahí se cae
# (SIGBUS al armar la swapchain): con sw los cuadros se copian por CPU y anda.
export LIBGL_KOPPER_DRI2=1
export MESA_VK_WSI_DEBUG=sw
exec "$@"

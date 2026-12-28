# Arch-Magic

**English** · [Español](README.es.md)

**Arch Linux on a phone, working side by side with Android.**

Arch-Magic runs a full Arch Linux ARM system on a RedMagic 10 Pro and connects it to the rest of the device: the screen, voice, the GPU, the fan, Android apps and the system interface itself. Everything runs on the phone. It began on a locked bootloader with temporary root; since December 15, 2026 the device is unlocked and runs Evolution X with permanent root. Both paths are documented.

![Arch Linux ARM on the RedMagic 10 Pro](capturas/fastfetch.jpg)

The project started in October 2026 as an experiment to see how far Linux could go on a phone. Within two months it was in daily use for coding, compiling and controlling the device itself. Since December 27 it also [runs full screen](#roadmap), with its own systemd and a KDE Plasma desktop, on a kernel built for this device.

[Installation (Spanish)](INSTALACION.md) · [Roadmap](#roadmap) · [Status](#status) · [Risks and limits](#risks-and-limits) · [Build log (Spanish)](BITACORA.md)

## What it solves

A flagship phone has CPU, memory and GPU to spare, and Android only lets you use part of it. Termux gets you a terminal, but it runs on Android's libc and can't execute programs built for regular Linux. With Arch alongside, the same device adds:

- **A complete development environment.** The Arch Linux ARM repos, the AUR, Node, Python, compilers, git and ssh, just like on a PC.
- **Android apps built on the phone.** Java 21, aapt2, d8 and apksigner, with no `sudo` and no Gradle. Apps are written, signed and installed without another computer.
- **An agent that operates the device.** Claude Code runs natively in Arch, reads the Android screen as text and performs precise gestures. It opens no network ports: it listens on a socket that only accepts root, ADB and the Arch user.
- **Voice control.** The physical slider opens the microphone. Closing it sends the request to Arch, and the answer is spoken aloud.
- **GPU access from Linux.** Vulkan and OpenGL through Mesa's open-source drivers, also used to run neural networks.
- **Hardware from the console.** Fan, temperatures and physical inputs. A KernelSU module also runs the fan on its own, following the skin and CPU temperatures.
- **Android's interface, changed from the inside.** A notification shade drawn inside SystemUI, a status bar that shows the time and notifications as text, neon icons and home screen widgets, all made from Arch. Nothing is flashed: they are KernelSU and LSPosed modules, overlays applied at runtime and regular apps.

## Measured results

All measured on the phone, a RedMagic 10 Pro with a Snapdragon 8 Elite.

| Test | Result |
|---|---|
| Read the Android screen, all windows included | 2.7 ms |
| Compile, sign and package an Android app | About 15 s |
| Build the GPU driver (Mesa) from scratch | 4 min 50 s |
| Graphics APIs available in Arch | Vulkan 1.4 and OpenGL 4.6 |
| Full-screen Mandelbrot, GPU vs. one CPU core | 28 to 61 times faster |
| Upscale a 3 MP photo 4x with Real-ESRGAN | 7 min 30 s |
| Simple voice question, until the answer starts | About 7 s |

<p align="center"><img src="capturas/gpu-mandelbrot.png" width="260" alt="Mandelbrot set computed by the GPU from Arch"><br><sub>1216×2688 Mandelbrot computed by the GPU from Arch</sub></p>

Two published apps came out of this setup: [RM-VidCamPro](https://github.com/gauchitodev/RM-VidCamPro), a video camera that switches lenses without interrupting the recording, and [Velocidad Libre](https://github.com/gauchitodev/velocidad-libre), which speaks your speed aloud while you travel.

## How it works

```
┌───────────── Android ─────────────┐      ┌──────────── Arch Linux ARM ───────────┐
│ Calls, camera, maps, apps         │      │ pacman, compilers, git, ssh           │
│ Accessibility service (Manos)     │◄────►│ Claude Code                           │
│ Microphone and speaker (Asistente)│ sock │ Slider and voice daemon               │
│ Local ADB, closed to the network  │      │ Mesa: Turnip (Vulkan), Zink (OpenGL)  │
│ SystemUI with an LSPosed module   │      │ Java, aapt2 and d8: APKs and modules  │
└─────────────────┬─────────────────┘      └───────────────────┬───────────────────┘
                  └──────── Android kernel 6.6 (GKI) ──────────┘
```

Arch lives in a chroot on top of the Android kernel. On this device it now runs on [Evolution X](https://github.com/devnotcc/nx789j-evox) with root from KernelSU Next, built into the ROM's kernel, so root survives reboots. The mounts don't: they are set up again on each entry (`arch` does it). Android keeps its apps and data.

On a locked device the original path still works: temporary root from [GhostLock](02-root/#camino-1--ghostlock-root-temporal-sin-desbloquear), with the bootloader locked, verified boot on and the fingerprint reader working.

The code for Manos and the voice assistant is not in this repository yet.

## Android's interface

Since December 15, 2026, part of Android's own interface is also made from Arch. Nothing is flashed and no system app is replaced: an LSPosed module runs inside SystemUI, KernelSU modules add overlays and services, and the rest are regular apps. All of it is written, built and installed on the phone.

<p align="center"><img src="capturas/cortina-neon.jpg" width="260" alt="Notification shade with the neon background, fluorescent tiles and the scrolling ribbon"> <img src="capturas/inicio-neon.jpg" width="260" alt="Home screen with the neon icons and the status bar pill"><br><sub>The notification shade (December 18) and the home screen with the neon icons (December 15)</sub></p>

- **Notification shade** ([`08-cortina/`](08-cortina/)). An LSPosed module that changes Android's shade from inside SystemUI: a black background with a fluorescent band that moves diagonally and changes color, quick settings tiles in fluorescent colors, and a scrolling ribbon with the day, a phrase, the battery and the next alarm. It also hides the status bar, which the pill replaces. The background is animated only while the shade is visible, at about 72 frames per second; closed, it draws nothing. Each part can be turned off without a reboot.
- **Status bar pill** (Manos). Replaces the clock and the notification icons with a colored pill: the time, a stamp that rotates through the system status (VPN, Bluetooth, signal, Wi-Fi, battery, sound, alarm, temperature) and the newest notification of each app, one at a time, in that app's color. Next to it, a band with one block per active state: microphone, camera, a call with its timer, screen recording and ongoing notifications. It hides when the shade opens and on the lock screen; since December 18 it stays in place when the volume panel appears.
- **Neon icons.** 74 icons drawn with Python and Pillow. The Pixel launcher doesn't use icon packs, so each app's own icon is replaced: 49 apps through fabricated overlays applied at runtime, without a reboot, and 15 through a KernelSU module with static overlays. 7 apps keep their original icon, because of split APKs or obfuscated resources.
- **Fan by temperature.** A KernelSU module reads the skin and CPU temperatures and sets the fan level: level 2 from 40 °C of skin temperature and level 5 from 44 °C; levels 3 and 5 when the CPU reaches 75 and 85 °C. Under load it checks every 5 s, at rest every 60 s, without waking the phone. A quick settings tile switches between automatic, on and off.
- **Widgets** ([`06-launcher/`](06-launcher/)). Temperatures and network speed, and shortcuts that run Termux scripts, in the colors of combination 141 from Sanzo Wada's *A Dictionary of Color Combinations*.

<p align="center"><img src="capturas/pastilla.gif" width="800" alt="The status bar pill, live"><br><sub>The pill live: the time, the rotating stamp (battery, signal) and the song playing</sub></p>

Of all this, only the shade's code is in this repository so far.

## Roadmap

The current stage is Arch taking over the whole screen, with its own systemd, on a kernel built for this device. The desktop started on the phone on December 27, 2026; what is left is making it good enough for daily use. The plan:

| Step | What it involves |
|---|---|
| 1. Unlock (done) | A full backup stored off the phone, then the bootloader. Done from RedMagicOS 10.0.9 with ZTE Family Toolbox 1.3.4 |
| 2. New base (done) | Stock firmware 11.0.4, then Evolution X (Android 17). Arch restored from the backup. Calls, data, camera and fingerprint are being checked in daily use |
| 3. Custom kernel (done) | The published kernel, built on a PC without changes, has been running on the phone since December 18. It is written through fastbootd, and the stock boot images of both slots (boot, init_boot, vendor_boot, dtbo, vbmeta) are backed up off the phone. Changes of our own come later |
| 4. Full-screen Arch (in progress) | An Arch Linux ARM image with KDE Plasma 6.8, started by devnotcc's [nx789j-linux](https://github.com/devnotcc/nx789j-linux) from a file in `/data` without touching any partition. Android stays one reboot away. Desktop, Wi-Fi, SSH over Tailscale, Claude Code and voice from the slider work. Mobile data does not connect yet, calls are not available and the phone gets very hot |
| 5. Android apps inside Arch (started) | [Waydroid](https://waydro.id), which runs Android in a container. It opens apps, but they are slow and Google services do not work yet |

<p align="center"><img src="capturas/plasma-acerca.jpg" width="300" alt="KDE System Settings, About this System: Arch Linux ARM, Plasma 6.8.4, kernel 6.6.92, Wayland, Adreno 830"><br><sub>Arch Linux ARM running full screen on the phone (December 2026)</sub></p>

The path opened in November 2026 with [devnotcc](https://github.com/devnotcc)'s work for this same model: [Evolution X](https://github.com/devnotcc/nx789j-evox), the [kernel source](https://github.com/devnotcc/android_kernel_nubia_nx789j) and a [Debian with KDE](https://github.com/devnotcc/nx789j-linux) that runs full screen on the Android kernel.

Open questions:

- **Firmware updates.** Resolved for the unlock: it worked from 10.0.9, and the 11.0.4 firmware was flashed afterwards. For future updates, see the anti-rollback rule under [Risks and limits](#risks-and-limits).
- **Compatibility.** In Waydroid, banking apps, copy-protected video and heavy games are the most doubtful cases.
- **Closed components.** The modem, the camera and several drivers depend on parts made for Android, so some of Android will remain underneath.

## Status

As of December 28, 2026.

| Component | Status |
|---|---|
| Arch in a chroot and Claude Code ([`03-chroot/`](03-chroot/)) | Daily use |
| Unlocked bootloader, Evolution X and KernelSU Next | Daily use since December 15 |
| Temporary root on a locked device, modem backup and debloat ([`02-root/`](02-root/), [`01-debloat/`](01-debloat/)) | Used until December 14; still valid for locked devices |
| Local ADB closed to the network and slider ([`04-input/`](04-input/)) | Daily use |
| Screen reading and control (Manos) | Daily use |
| Status bar pill (Manos) | Daily use since December 15 |
| Notification shade, LSPosed module ([`08-cortina/`](08-cortina/)) | Daily use since December 16 |
| Neon icons (overlays and a KernelSU module) | Daily use since December 15 |
| Fan by temperature (KernelSU module) | Daily use since December 15 |
| Temperature and shortcut widgets ([`06-launcher/`](06-launcher/)) | Daily use |
| Voice assistant ([`05-voice/`](05-voice/)) | Daily use |
| Building Android apps from Arch | Working |
| Vulkan, OpenGL and Real-ESRGAN on the GPU ([`07-gpu/`](07-gpu/)) | Working |
| Graphical programs through Termux:X11 | Working |
| Sway with mobile and desktop modes ([`sway/`](sway/)) | Written and tested on a PC; not yet on the phone |
| Arch without root, using proot | Written; untested on this device |
| `sudo` with fingerprint | Tested on a PC; on hold |
| Shoulder triggers | On hold: they send no events outside game mode |
| Custom kernel (unmodified build) | In use since December 18 |
| Full-screen Arch with KDE Plasma | Boots on the phone since December 27; still being tuned |
| On-screen keyboard and touch mouse mode, full-screen Arch | Written; being tried on the phone |
| Waydroid, full-screen Arch | Opens apps; slow, without working Google services |
| Mobile data, full-screen Arch | The SIM registers; no data connection yet |

## Risks and limits

- **The firmware stays frozen (locked path).** GhostLock uses a kernel flaw (CVE-2026-43499). As long as the device is vulnerable to it, a malicious app could use it too: install few apps, from sources you trust.
- **Root lasts until reboot (locked path).** Mounts and services have to be set up again afterwards; here a shortcut does it.
- **Anti-rollback fuses (unlocked path).** From RedMagicOS 11.0.14 and the Android 17 firmware onwards, never flash the boot-chain partitions (xbl, tz, abl, hyp, uefi, aop, devcfg, keymaster): they burn eFuses permanently. Never touch persist, modemst, fsg or metadata, and block official OTA updates. System partitions can be updated on their own.
- **ADB becomes root.** The port must be closed to the network with the [lock script](04-input/#el-candado-del-5555).
- **Modules inside SystemUI.** The shade module runs inside the system interface, so a fault there can make it crash again and again. It can be switched off live or with a system property, and KernelSU's safe mode starts with every module off. If Android offers a factory reset after repeated crashes, choose Try again: see [`08-cortina/`](08-cortina/#si-algo-sale-mal).
- **Heat.** While compiling, the two fast cores reach 104 °C within seconds. The build scripts leave them out and pause at 70 °C.
- **Unlocking is a different level of risk.** It wipes the phone, voids the warranty and can leave it unusable or without an IMEI.

Before starting, read the [full precautions (Spanish)](INSTALACION.md#antes-de-empezar).

## Device

| | |
|---|---|
| Model | RedMagic 10 Pro (NX789J Global / NX789S China) |
| SoC | Qualcomm Snapdragon 8 Elite (SM8750), Adreno 830 GPU |
| Display | 7", 1216×2688 |
| Extras | Internal fan, physical slider, shoulder triggers, 7050 mAh battery |
| Firmware | Stock 11.0.4 global under Evolution X (Android 17, kernel 6.6.92). Originally RedMagicOS 10.0.9 EEA |

## Credits and references

- [GhostLock](https://github.com/YuKongA/ghostlock-app) and [KernelSU](https://kernelsu.org): temporary root
- **SYXZ**, author of ZTE Family Toolbox, and **AdaUnlocked**, for the [unlock guide on XDA](https://xdaforums.com/t/red-magic-11-pro-guide-bootloader-unlock-free-also-support-rm10-pad3pro-z70u-z80u-unlock-zte-family-toolbox.4780930/)
- [RedMagic 10 Pro thread on XDA](https://xdaforums.com/t/redmagic-10-pro.4711211/) and the [RedMagic wiki](https://mkonic.github.io/redmagic-wiki/rm10pro/overview)
- [devnotcc](https://github.com/devnotcc): Evolution X, the kernel and Debian for the NX789J, the 11.0.4 firmware package, and advice on the unlock order. The full-screen Arch image builds on the nx789j-linux launcher, its services and its Mesa patches
- **Hammad Yasin** ([HammadY2346](https://github.com/HammadY2346)), who runs the RedMagic 10 Pro Telegram group: the Toolbox 1.3.4 release, the unlock guide, the anti-rollback rules and [ZeroARB Toolkit](https://github.com/HammadY2346/ZeroARB-Toolkit)
- The RedMagic 10 Pro Telegram community, for answering questions in real time
- [KernelSU Next](https://github.com/KernelSU-Next/KernelSU-Next): permanent root
- [Evolution X](https://evolution-x.org): the ROM this port is based on
- [Termux](https://termux.dev) and [Termux:X11](https://github.com/termux/termux-x11)
- [Mesa](https://mesa3d.org): Turnip and Zink
- [Real-ESRGAN](https://github.com/xinntao/Real-ESRGAN-ncnn-vulkan) and [ncnn](https://github.com/Tencent/ncnn)
- [NeoZygisk](https://github.com/JingMatrix/NeoZygisk), [Vector](https://github.com/JingMatrix/Vector) (JingMatrix's LSPosed) and the [Xposed API](https://api.xposed.info): the base of the shade module
- *A Dictionary of Color Combinations*, by Sanzo Wada: the colors of the widgets
- [Unexpected Keyboard](https://github.com/Julow/Unexpected-Keyboard), [FUTO Voice Input](https://voiceinput.futo.org) and [Lawnchair](https://lawnchair.app)

## License

[MIT](LICENSE). The photographs have their own terms: see [NOTICE](NOTICE).

---

Developed in Flores, Uruguay, by [gauchitodev](https://github.com/gauchitodev), agricultural machinery operator and author of [sway-deere](https://github.com/gauchitodev/sway-deere).

# Dumpuseros for Xiaomi Redmi Note 8 Pro (`begonia`)

Build scripts and CI configuration to compile **Dumpuseros** (based on AviumUI 16.2 / Android 16, rebranded to `Dumpuseros`) from source for **`begonia`** (MediaTek Helio G90T / `mt6785`).

## Trees Used
| Path | Repository | Branch |
| --- | --- | --- |
| Base Manifest | `AviumUI/android_manifests` | `avium-16.2` |
| `device/redmi/begonia` | `WuXing90/device_redmi_begonia` | `avium-16.2` |
| `vendor/redmi/begonia` | `WuXing90/vendor_redmi_begonia` | `avium-16.2` |
| `kernel/xiaomi/mt6785` | `WuXing90/begonia_kernel_dev` | `Suzaku-bka` |
| `hardware/mediatek` | `WuXing90/hardware_mediatek` | `bka` |
| `hardware/xiaomi` | `WuXing90/hardware_xiaomi` | `lineage-23.0` |
| `device/mediatek/sepolicy_vndr` | `LineageOS/android_device_mediatek_sepolicy_vndr` | `lineage-23.2` |

> **Why AviumUI 16.2 is the default base:** `WuXing90`'s `avium-16.2` trees were built directly for `AviumUI/android_manifests` (`avium-16.2`), which already includes lockscreen/depth customization (`AviumLockscreenEdit`), blur toggles, `vendor/lineage`, and `TARGET_KERNEL_SOURCE` inline kernel building. `scripts/adapt_trees.sh` rebrands the build output and version strings to `Dumpuseros`.

---

## Local Build (CachyOS / Arch or Ubuntu)

1. Mount a dedicated **`ext4` partition** with **300–400 GB free** (e.g. `/mnt/aosp` — **never** build on `ntfs`).
2. Run from a TTY (`Ctrl+Alt+F3`) inside `tmux` with browsers/desktop closed:
   ```bash
   ROM_DIR=/mnt/aosp SWAP_GB=40 CCACHE_GB=40 JOBS=2 bash scripts/local_build.sh
   ```
   - Supports both **CachyOS/Arch (`pacman`)** and **Ubuntu/Debian (`apt-get`)**.
   - Automatically verifies the filesystem is not `ntfs`/`vfat`, creates a 40 GB swapfile, disables `/dev/zram0` to save dual-core CPU cycles, caps Java/Go memory (`_JAVA_OPTIONS="-Xmx4g"`, `GOMEMLIMIT=6GiB`), and enables `ccache`.
   - Builds **Vanilla** (`WITH_GMS=false`) by default; pass `WITH_GMS=true` only after syncing `vendor/pixel/{gms,clocks,sounds}` via `avium get_gms`.
   - Drop to `JOBS=1` if your 8 GB RAM machine freezes during `lld` linking.

---

## GitHub Actions

Standard free GitHub-hosted `ubuntu-22.04` runners only have ~72 GB total disk and cannot fit Android 16 `source` + `out/`. Attach a **self-hosted runner** (250+ GB Linux SSD, 16–32+ GB RAM) and trigger **Make dumpuseros for begonia v3** from the **Actions** tab with `runner: self-hosted` and `rom_base: avium`.

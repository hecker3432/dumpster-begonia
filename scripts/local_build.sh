#!/usr/bin/env bash
set -euo pipefail

# Local dual-boot Linux builder for ReforgeOS / dumpuseros (begonia, AOSP 16)
# Usage:
#   ROM_DIR=/path/to/rom_dir bash scripts/local_build.sh
# Optional env vars:
#   AOSP_BRANCH=android-16.0.0_r1
#   BUILD_TYPE=userdebug
#   ROM_NAME=dumpuseros
#   SWAP_GB=28
#   JOBS=2
#   REMOVE_DOT_REPO=1

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROM_DIR="${ROM_DIR:-$HOME/rom-begonia}"
ROM_NAME="${ROM_NAME:-dumpuseros}"
DEVICE="begonia"
AOSP_BRANCH="${AOSP_BRANCH:-android-16.0.0_r1}"
BUILD_TYPE="${BUILD_TYPE:-userdebug}"
SWAP_GB="${SWAP_GB:-28}"
JOBS="${JOBS:-2}"
REMOVE_DOT_REPO="${REMOVE_DOT_REPO:-1}"

echo "==> Building ${ROM_NAME} (${DEVICE}) in ${ROM_DIR}"
echo "==> Branch: ${AOSP_BRANCH} | Variant: ${BUILD_TYPE} | Jobs: -j${JOBS} | Swap: ${SWAP_GB}G"

mkdir -p "${ROM_DIR}"

# 1. Install build dependencies
sudo apt-get update
sudo apt-get install -y --no-install-recommends \
  bc bison build-essential ccache curl flex g++-multilib gcc-multilib \
  git git-lfs gnupg gperf imagemagick lib32ncurses5-dev lib32readline-dev \
  lib32z1-dev libelf-dev liblz4-tool libncurses5 libncurses5-dev \
  libsdl1.2-dev libssl-dev libxml2 libxml2-utils lzop pngcrush \
  rsync schedtool squashfs-tools xsltproc zip zlib1g-dev \
  python3 python-is-python3 patchelf zstd

if ! command -v repo >/dev/null 2>&1; then
  sudo mkdir -p /usr/local/bin
  sudo curl -sL https://storage.googleapis.com/git-repo-downloads/repo -o /usr/local/bin/repo
  sudo chmod a+x /usr/local/bin/repo
fi

# 2. Setup zram + large swapfile (essential for 8GB RAM during soong_build & linking)
if sudo modprobe zram 2>/dev/null && [ ! -e /dev/zram0 ] || ! swapon --show | grep -q zram0; then
  echo 4G | sudo tee /sys/block/zram0/disksize >/dev/null 2>&1 || true
  sudo mkswap /dev/zram0 >/dev/null 2>&1 || true
  sudo swapon -p 100 /dev/zram0 2>/dev/null || true
fi

SWAP_FILE="${ROM_DIR}/swapfile"
if ! swapon --show | grep -q "${SWAP_FILE}"; then
  echo "==> Creating ${SWAP_GB}G swapfile at ${SWAP_FILE}..."
  sudo fallocate -l "${SWAP_GB}G" "${SWAP_FILE}"
  sudo chmod 600 "${SWAP_FILE}"
  sudo mkswap "${SWAP_FILE}"
  sudo swapon -p 10 "${SWAP_FILE}"
fi
sudo sysctl -w vm.swappiness=80 >/dev/null
free -h

# 3. Sync AOSP 16 (shallow, linux-only)
cd "${ROM_DIR}"
if [ ! -d ".repo" ] && [ ! -f "build/envsetup.sh" ]; then
  repo init -u https://android.googlesource.com/platform/manifest \
    -b "${AOSP_BRANCH}" \
    --depth=1 \
    -p linux
  repo sync -c --no-clone-bundle --no-tags --optimized-fetch -j4
fi

# 4. Clone begonia trees
rm -rf device/redmi/begonia vendor/redmi/begonia kernel/xiaomi/mt6785 \
       hardware/mediatek hardware/xiaomi device/mediatek/sepolicy_vndr

git clone --depth=1 -b avium-16.2 https://github.com/WuXing90/device_redmi_begonia.git device/redmi/begonia
git clone --depth=1 -b avium-16.2 https://github.com/WuXing90/vendor_redmi_begonia.git vendor/redmi/begonia
git clone --depth=1 -b Suzaku-bka https://github.com/WuXing90/begonia_kernel_dev.git kernel/xiaomi/mt6785
git clone --depth=1 -b bka https://github.com/WuXing90/hardware_mediatek.git hardware/mediatek
git clone --depth=1 -b lineage-23.0 https://github.com/WuXing90/hardware_xiaomi.git hardware/xiaomi
git clone --depth=1 -b lineage-23.2 https://github.com/LineageOS/android_device_mediatek_sepolicy_vndr.git device/mediatek/sepolicy_vndr

# 5. Adapt trees for Pure AOSP 16
chmod +x "${SCRIPT_DIR}/adapt_trees.sh"
"${SCRIPT_DIR}/adapt_trees.sh" "${ROM_DIR}" "${ROM_NAME}"

# 6. Optional .repo cleanup to save ~40GB
if [ "${REMOVE_DOT_REPO}" = "1" ] && [ -d ".repo" ]; then
  echo "==> Removing .repo to reclaim disk space..."
  rm -rf .repo
fi

# 7. Compile
export USE_CCACHE=0
export _JAVA_OPTIONS="-Xmx4g"

set +u
source build/envsetup.sh
REL_CFG=""
for candidate in bp2a bp1a ap4a trunk_staging; do
  if [ -f "build/release/build_config/${candidate}.scl" ] || [ -d "build/release/aconfig/${candidate}" ]; then
    REL_CFG="${candidate}"
    break
  fi
done
echo "==> Lunch: ${ROM_NAME}_${DEVICE}-${REL_CFG:-bp2a}-${BUILD_TYPE}"
lunch "${ROM_NAME}_${DEVICE}-${REL_CFG:-bp2a}-${BUILD_TYPE}"
set -u

export BUILD_DISPLAY_ID="${ROM_NAME}-16-$(date +%Y%m%d)"
m -j"${JOBS}" otapackage

echo "==> Build finished! Output:"
ls -lh "out/target/product/${DEVICE}/"*.zip

#!/usr/bin/env bash
set -euo pipefail

# Local Linux builder for Dumpuseros (begonia, AviumUI 16.2 / Android 16)
# Supports Arch/CachyOS (pacman) and Debian/Ubuntu (apt-get).
#
# Usage:
#   ROM_DIR=/mnt/aosp bash scripts/local_build.sh
#   # Or using a 390G ext4 image file stored on an NTFS drive (no repartitioning):
#   LOOP_IMG=/run/media/harshit/Mygamea/aosp.img ROM_DIR=/mnt/aosp bash scripts/local_build.sh
#
# Optional env vars:
#   LOOP_IMG=""               # path to ext4 .img on NTFS (created & loop-mounted at ROM_DIR)
#   LOOP_SIZE_GB=390
#   ROM_BASE=avium            # avium (recommended), lineage, or aosp
#   ROM_BRANCH=avium-16.2     # defaults: avium-16.2 / lineage-23.2 / android-16.0.0_r1
#   BUILD_TYPE=userdebug
#   ROM_NAME=Dumpuseros
#   ROM_MAINTAINER=hecker3432
#   WITH_GMS=false            # true requires syncing vendor/pixel/{gms,clocks,sounds}
#   SWAP_GB=40
#   SWAP_FILE=""              # defaults to /swap/swapfile when LOOP_IMG is set, else ${ROM_DIR}/swapfile
#   DISABLE_ZRAM=1            # 1 frees CPU/RAM from zram compression when disk swap is active
#   CCACHE_GB=40
#   SYNC_JOBS=2               # keep low on slow WiFi; repo sync resumes cleanly if interrupted
#   JOBS=2                    # use JOBS=1 if linking freezes or OOMs on 8GB RAM
#   REMOVE_DOT_REPO=0
#   SKIP_SPACE_CHECK=0

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROM_DIR="${ROM_DIR:-/mnt/aosp}"
LOOP_IMG="${LOOP_IMG:-}"
LOOP_SIZE_GB="${LOOP_SIZE_GB:-390}"
ROM_BASE="${ROM_BASE:-avium}"
ROM_NAME="${ROM_NAME:-Dumpuseros}"
ROM_MAINTAINER="${ROM_MAINTAINER:-hecker3432}"
WITH_GMS="${WITH_GMS:-false}"
DEVICE="begonia"
BUILD_TYPE="${BUILD_TYPE:-userdebug}"
SWAP_GB="${SWAP_GB:-40}"
SWAP_FILE="${SWAP_FILE:-}"
DISABLE_ZRAM="${DISABLE_ZRAM:-1}"
CCACHE_GB="${CCACHE_GB:-40}"
SYNC_JOBS="${SYNC_JOBS:-2}"
JOBS="${JOBS:-2}"
REMOVE_DOT_REPO="${REMOVE_DOT_REPO:-0}"
SKIP_SPACE_CHECK="${SKIP_SPACE_CHECK:-0}"

case "${ROM_BASE}" in
  avium)
    ROM_BRANCH="${ROM_BRANCH:-avium-16.2}"
    MANIFEST_URL="https://github.com/AviumUI/android_manifests"
    ;;
  lineage)
    ROM_BRANCH="${ROM_BRANCH:-lineage-23.2}"
    MANIFEST_URL="https://github.com/LineageOS/android.git"
    ;;
  aosp)
    ROM_BRANCH="${ROM_BRANCH:-android-16.0.0_r1}"
    MANIFEST_URL="https://android.googlesource.com/platform/manifest"
    ;;
  *)
    echo "ERROR: Invalid ROM_BASE='${ROM_BASE}'. Use 'avium', 'lineage', or 'aosp'."
    exit 1
    ;;
esac

echo "==> Building ${ROM_NAME} (${DEVICE}) in ${ROM_DIR}"
echo "==> Base: ${ROM_BASE} (${ROM_BRANCH}) | Variant: ${BUILD_TYPE} | Jobs: -j${JOBS} | Swap: ${SWAP_GB}G | Ccache: ${CCACHE_GB}G"

if [ -n "${LOOP_IMG}" ]; then
  sudo mkdir -p "${ROM_DIR}"
  if ! mountpoint -q "${ROM_DIR}"; then
    if [ ! -f "${LOOP_IMG}" ]; then
      IMG_DIR="$(dirname "${LOOP_IMG}")"
      mkdir -p "${IMG_DIR}"
      IMG_AVAIL_GB="$(df -BG --output=avail "${IMG_DIR}" | tail -1 | tr -dc '0-9')"
      if [ "${SKIP_SPACE_CHECK}" != "1" ] && [ "${IMG_AVAIL_GB}" -lt "${LOOP_SIZE_GB}" ]; then
        echo "ERROR: ${IMG_DIR} has ${IMG_AVAIL_GB}G free, need at least ${LOOP_SIZE_GB}G for ${LOOP_IMG}."
        exit 1
      fi
      echo "==> Creating ${LOOP_SIZE_GB}G ext4 loop image at ${LOOP_IMG}..."
      truncate -s "${LOOP_SIZE_GB}G" "${LOOP_IMG}"
      mkfs.ext4 -F -L aosp_build "${LOOP_IMG}"
    fi
    echo "==> Mounting ${LOOP_IMG} at ${ROM_DIR}..."
    sudo mount -o loop,noatime "${LOOP_IMG}" "${ROM_DIR}"
    sudo chown -R "$(id -u):$(id -g)" "${ROM_DIR}"
  fi
fi

mkdir -p "${ROM_DIR}"

# 1. Validate filesystem type and free disk space before downloading ~80GB+
FS_TYPE="$(df -T "${ROM_DIR}" | awk 'NR==2 {print $2}')"
AVAIL_GB="$(df -BG --output=avail "${ROM_DIR}" | tail -1 | tr -dc '0-9')"
echo "==> Filesystem at ${ROM_DIR}: ${FS_TYPE} (${AVAIL_GB}G free)"

case "${FS_TYPE}" in
  ntfs|ntfs3|fuseblk|vfat|exfat|tmpfs)
    echo "ERROR: ${ROM_DIR} is on '${FS_TYPE}', which cannot build Android (case-sensitivity/symlinks/permissions)."
    echo "Mount an ext4 (recommended) or btrfs partition and pass ROM_DIR=/path/to/ext4/mount."
    exit 1
    ;;
esac

if [ "${SKIP_SPACE_CHECK}" != "1" ] && [ "${AVAIL_GB}" -lt 250 ]; then
  echo "ERROR: Only ${AVAIL_GB}G free at ${ROM_DIR}. At least 250G+ (400G recommended) is needed for source + swap + out/."
  echo "Set SKIP_SPACE_CHECK=1 to override."
  exit 1
fi

# 2. Install build dependencies (CachyOS/Arch or Ubuntu/Debian)
install_deps() {
  if command -v pacman >/dev/null 2>&1; then
    echo "==> Installing build dependencies via pacman (CachyOS/Arch)..."
    sudo pacman -S --needed --noconfirm \
      base-devel git git-lfs repo ccache android-tools \
      bc bison flex gperf lz4 rsync zip unzip squashfs-tools \
      libxml2 curl inetutils jdk-openjdk patchelf zstd \
      python ncurses lib32-ncurses lib32-zlib
  elif command -v apt-get >/dev/null 2>&1; then
    echo "==> Installing build dependencies via apt-get (Debian/Ubuntu)..."
    sudo apt-get update
    sudo apt-get install -y --no-install-recommends \
      bc bison build-essential ccache curl flex g++-multilib gcc-multilib \
      git git-lfs gnupg gperf imagemagick lib32ncurses5-dev lib32readline-dev \
      lib32z1-dev libelf-dev liblz4-tool libncurses5 libncurses5-dev \
      libsdl1.2-dev libssl-dev libxml2 libxml2-utils lzop pngcrush \
      rsync schedtool squashfs-tools xsltproc zip zlib1g-dev \
      python3 python-is-python3 patchelf zstd
  else
    echo "ERROR: Unsupported package manager (expected pacman or apt-get)."
    exit 1
  fi
}

install_deps

if ! command -v repo >/dev/null 2>&1; then
  sudo mkdir -p /usr/local/bin
  sudo curl -sL https://storage.googleapis.com/git-repo-downloads/repo -o /usr/local/bin/repo
  sudo chmod a+x /usr/local/bin/repo
fi

git lfs install --skip-repo >/dev/null 2>&1 || true
if [ -z "$(git config --global user.name || true)" ]; then
  git config --global user.name "${ROM_MAINTAINER}"
fi
if [ -z "$(git config --global user.email || true)" ]; then
  git config --global user.email "builder@localhost"
fi

# 3. Setup large disk swapfile (and optionally disable zram so dual-core CPUs don't thrash)
if [ -z "${SWAP_FILE}" ]; then
  if [ -n "${LOOP_IMG}" ]; then
    SWAP_FILE="/swap/swapfile"
  else
    SWAP_FILE="${ROM_DIR}/swapfile"
  fi
fi

SWAP_DIR="$(dirname "${SWAP_FILE}")"
SWAP_PROBE="${SWAP_DIR}"
if [ ! -d "${SWAP_PROBE}" ]; then
  SWAP_PROBE="$(dirname "${SWAP_DIR}")"
fi
SWAP_PARENT_FS="$(df -T "${SWAP_PROBE}" 2>/dev/null | awk 'NR==2 {print $2}' || echo "${FS_TYPE}")"

if ! swapon --show | grep -q "${SWAP_FILE}"; then
  echo "==> Creating ${SWAP_GB}G swapfile at ${SWAP_FILE} (fs=${SWAP_PARENT_FS})..."
  if [ "${SWAP_PARENT_FS}" = "btrfs" ]; then
    if [ ! -d "${SWAP_DIR}" ]; then
      # Dedicated btrfs subvolume avoids snapper snapshot conflicts on /
      sudo btrfs subvolume create "${SWAP_DIR}"
    fi
    if btrfs filesystem mkswapfile --help >/dev/null 2>&1; then
      sudo btrfs filesystem mkswapfile -s "${SWAP_GB}G" -U clear "${SWAP_FILE}"
    else
      sudo truncate -s 0 "${SWAP_FILE}"
      sudo chattr +C "${SWAP_FILE}"
      sudo dd if=/dev/zero of="${SWAP_FILE}" bs=1M count="$((SWAP_GB * 1024))" status=progress
      sudo chmod 600 "${SWAP_FILE}"
      sudo mkswap "${SWAP_FILE}"
    fi
  elif [ -n "${LOOP_IMG}" ] && [[ "${SWAP_FILE}" == "${ROM_DIR}"/* ]]; then
    # Use dd inside loop images so swap blocks are physically allocated on the host FS
    sudo mkdir -p "${SWAP_DIR}"
    sudo dd if=/dev/zero of="${SWAP_FILE}" bs=1M count="$((SWAP_GB * 1024))" status=progress
    sudo chmod 600 "${SWAP_FILE}"
    sudo mkswap "${SWAP_FILE}"
  else
    sudo mkdir -p "${SWAP_DIR}"
    sudo fallocate -l "${SWAP_GB}G" "${SWAP_FILE}" || \
      sudo dd if=/dev/zero of="${SWAP_FILE}" bs=1M count="$((SWAP_GB * 1024))" status=progress
    sudo chmod 600 "${SWAP_FILE}"
    sudo mkswap "${SWAP_FILE}"
  fi
  sudo swapon -p 10 "${SWAP_FILE}"
fi

if [ "${DISABLE_ZRAM}" = "1" ] && swapon --show | grep -q "/dev/zram0"; then
  echo "==> Disabling /dev/zram0 to preserve CPU/RAM for compilation..."
  sudo swapoff /dev/zram0 || true
fi

sudo sysctl -w vm.swappiness=60 >/dev/null
free -h

# 4. Sync ROM source (shallow single-branch, resumable if WiFi drops)
cd "${ROM_DIR}"
if [ ! -d ".repo" ] && [ ! -f "build/envsetup.sh" ]; then
  if [ "${ROM_BASE}" = "aosp" ]; then
    repo init -u "${MANIFEST_URL}" -b "${ROM_BRANCH}" --depth=1 -p linux
  else
    repo init -u "${MANIFEST_URL}" -b "${ROM_BRANCH}" --depth=1 --git-lfs -p linux
  fi
fi

if [ ! -f "build/envsetup.sh" ]; then
  for attempt in 1 2 3; do
    echo "==> Syncing source (attempt ${attempt}/3, -j${SYNC_JOBS})..."
    if repo sync -c --no-clone-bundle --no-tags --optimized-fetch -j"${SYNC_JOBS}"; then
      break
    fi
    if [ "${attempt}" = "3" ]; then
      echo "ERROR: repo sync failed after 3 attempts; re-run script to resume from where it left off."
      exit 1
    fi
    sleep 10
  done
fi

# 5. Clone begonia trees
rm -rf device/redmi/begonia vendor/redmi/begonia kernel/xiaomi/mt6785 \
       hardware/mediatek hardware/xiaomi device/mediatek/sepolicy_vndr

git clone --depth=1 -b avium-16.2 https://github.com/WuXing90/device_redmi_begonia.git device/redmi/begonia
git clone --depth=1 -b avium-16.2 https://github.com/WuXing90/vendor_redmi_begonia.git vendor/redmi/begonia
git clone --depth=1 -b Suzaku-bka https://github.com/WuXing90/begonia_kernel_dev.git kernel/xiaomi/mt6785
git clone --depth=1 -b bka https://github.com/WuXing90/hardware_mediatek.git hardware/mediatek
git clone --depth=1 -b lineage-23.0 https://github.com/WuXing90/hardware_xiaomi.git hardware/xiaomi
git clone --depth=1 -b lineage-23.2 https://github.com/LineageOS/android_device_mediatek_sepolicy_vndr.git device/mediatek/sepolicy_vndr

# 6. Adapt & rebrand trees to Dumpuseros
chmod +x "${SCRIPT_DIR}/adapt_trees.sh"
ROM_MAINTAINER="${ROM_MAINTAINER}" WITH_GMS="${WITH_GMS}" \
  "${SCRIPT_DIR}/adapt_trees.sh" "${ROM_DIR}" "${ROM_NAME}" "${ROM_BASE}"

# 7. Optional .repo cleanup
if [ "${REMOVE_DOT_REPO}" = "1" ] && [ -d ".repo" ]; then
  echo "==> Removing .repo to reclaim disk space..."
  rm -rf .repo
fi

# 8. Configure ccache & memory caps
if [ "${CCACHE_GB}" -gt 0 ]; then
  export USE_CCACHE=1
  export CCACHE_EXEC="$(command -v ccache)"
  export CCACHE_DIR="${ROM_DIR}/.ccache"
  mkdir -p "${CCACHE_DIR}"
  ccache -M "${CCACHE_GB}G"
else
  export USE_CCACHE=0
fi

export _JAVA_OPTIONS="-Xmx4g"
export GOMEMLIMIT=6GiB
export GOGC=50

# 9. Lunch & Compile
set +u
source build/envsetup.sh
REL_CFG=""
for candidate in bp4a bp2a bp1a ap4a trunk_staging; do
  if [ -f "build/release/build_config/${candidate}.scl" ] || [ -d "build/release/aconfig/${candidate}" ]; then
    REL_CFG="${candidate}"
    break
  fi
done

if [ "${ROM_BASE}" = "aosp" ]; then
  LUNCH_TARGET="${ROM_NAME}_${DEVICE}-${REL_CFG:-bp4a}-${BUILD_TYPE}"
else
  LUNCH_TARGET="lineage_${DEVICE}-${REL_CFG:-bp4a}-${BUILD_TYPE}"
fi

echo "==> Lunch: ${LUNCH_TARGET}"
lunch "${LUNCH_TARGET}"
set -u

export BUILD_DISPLAY_ID="${ROM_NAME}-16-$(date +%Y%m%d)"
if [ "${ROM_BASE}" = "aosp" ]; then
  m -j"${JOBS}" otapackage
else
  m -j"${JOBS}" bacon
fi

echo "==> Build finished! Output:"
ls -lh "out/target/product/${DEVICE}/"*.zip

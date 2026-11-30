#!/usr/bin/env bash
set -euo pipefail

ROM_DIR="${1:?Usage: $0 <ROM_DIR> [ROM_NAME] [MODE: avium|lineage|aosp]}"
ROM_NAME="${2:-Dumpuseros}"
MODE="${3:-avium}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
DEVICE_DIR="${ROM_DIR}/device/redmi/begonia"
MAINTAINER="${ROM_MAINTAINER:-hecker3432}"
ENABLE_GMS="${WITH_GMS:-false}"

if [ ! -d "${DEVICE_DIR}" ]; then
  echo "ERROR: Device tree not found at ${DEVICE_DIR}"
  exit 1
fi

echo "==> Adapting ${DEVICE_DIR} for ${ROM_NAME} (mode=${MODE})..."

strip_avium_flags() {
  local mk_file="$1"
  sed -i '/^AVIUM_/d' "${mk_file}"
  sed -i '/^WITH_GMS/d' "${mk_file}"
  sed -i '/^TARGET_INCLUDE_GOOGLEIME/d' "${mk_file}"
  sed -i '/^TARGET_GOOGLEIME_OVERRIDE_IME/d' "${mk_file}"
  sed -i '/^TARGET_FORCE_ENABLE_BLUR/d' "${mk_file}"
  sed -i '/^TARGET_USES_GSANS/d' "${mk_file}"
  sed -i '/^TARGET_SUPPORTS_QUICK_TAP/d' "${mk_file}"
  sed -i '/^PRODUCT_NO_CAMERA/d' "${mk_file}"
}

append_branding_once() {
  local mk_file="$1"
  local prop_prefix
  prop_prefix="$(echo "${ROM_NAME}" | tr '[:upper:]' '[:lower:]')"
  if ! grep -q "ro.${prop_prefix}.device=" "${mk_file}"; then
    cat <<EOF >> "${mk_file}"

# ${ROM_NAME} Branding
PRODUCT_SYSTEM_DEFAULT_PROPERTIES += \\
    ro.${prop_prefix}.device=begonia \\
    ro.${prop_prefix}.version=16
EOF
  fi
}

install_custom_widgets() {
  local mk_file="$1"
  local widget_src="${REPO_ROOT}/packages/DumpuserosWidgets"
  if [ -d "${widget_src}" ]; then
    rm -rf "${DEVICE_DIR}/DumpuserosWidgets"
    cp -r "${widget_src}" "${DEVICE_DIR}/DumpuserosWidgets"
    if ! grep -q "DumpuserosWidgets" "${mk_file}"; then
      cat <<EOF >> "${mk_file}"

# Bundled Nothing-style Widgets
PRODUCT_PACKAGES += \\
    DumpuserosWidgets
EOF
    fi
  fi
}

write_lineage_android_products() {
  local desc="$1"
  cat <<EOF > "${DEVICE_DIR}/AndroidProducts.mk"
#
# Auto-adapted for ${ROM_NAME} (${desc})
#

PRODUCT_MAKEFILES := \\
    \$(LOCAL_DIR)/lineage_begonia.mk

COMMON_LUNCH_CHOICES := \\
    lineage_begonia-bp4a-userdebug \\
    lineage_begonia-bp4a-user \\
    lineage_begonia-bp2a-userdebug \\
    lineage_begonia-userdebug
EOF
}

if [ "${MODE}" = "avium" ]; then
  TARGET_MK="${DEVICE_DIR}/lineage_begonia.mk"
  if [ ! -f "${TARGET_MK}" ]; then
    echo "ERROR: Expected ${TARGET_MK} in avium mode"
    exit 1
  fi

  # Avoid failing on missing vendor/pixel/{gms,clocks,sounds} unless WITH_GMS=true is explicitly requested
  if [ "${ENABLE_GMS}" != "true" ]; then
    sed -i 's/^WITH_GMS := .*/WITH_GMS := false/' "${TARGET_MK}"
  fi
  sed -i 's/^AVIUM_IS_OFFICIAL := .*/AVIUM_IS_OFFICIAL := false/' "${TARGET_MK}"
  sed -i "s/^AVIUM_MAINTAINER := .*/AVIUM_MAINTAINER := ${MAINTAINER}/" "${TARGET_MK}"
  append_branding_once "${TARGET_MK}"
  write_lineage_android_products "AviumUI 16.2 / Android 16"

  # Rebrand ROM version & ZIP package name from AviumUI to ROM_NAME while keeping ro.avium.* keys intact
  AVIUM_VER_MK="${ROM_DIR}/vendor/avium/config/version.mk"
  if [ -f "${AVIUM_VER_MK}" ]; then
    sed -i "s/AviumUI/${ROM_NAME}/g" "${AVIUM_VER_MK}"
  fi

elif [ "${MODE}" = "lineage" ]; then
  TARGET_MK="${DEVICE_DIR}/lineage_begonia.mk"
  if [ ! -f "${TARGET_MK}" ]; then
    echo "ERROR: Expected ${TARGET_MK} in lineage mode"
    exit 1
  fi
  strip_avium_flags "${TARGET_MK}"
  append_branding_once "${TARGET_MK}"
  write_lineage_android_products "LineageOS 23.2 / Android 16"

elif [ "${MODE}" = "aosp" ]; then
  TARGET_MK="${DEVICE_DIR}/${ROM_NAME}_begonia.mk"
  SOURCE_MK="${DEVICE_DIR}/lineage_begonia.mk"

  if [ -f "${SOURCE_MK}" ]; then
    cp "${SOURCE_MK}" "${TARGET_MK}"
    sed -i '/vendor\/lineage\/config\/common_full_phone\.mk/d' "${TARGET_MK}"
    strip_avium_flags "${TARGET_MK}"
    sed -i "s/^PRODUCT_NAME := .*/PRODUCT_NAME := ${ROM_NAME}_begonia/" "${TARGET_MK}"
    rm -f "${SOURCE_MK}"
  else
    cat <<EOF > "${TARGET_MK}"
\$(call inherit-product, \$(SRC_TARGET_DIR)/product/core_64_bit.mk)
\$(call inherit-product, \$(SRC_TARGET_DIR)/product/full_base_telephony.mk)
\$(call inherit-product, \$(SRC_TARGET_DIR)/product/product_launched_with_p.mk)
\$(call inherit-product, device/redmi/begonia/device.mk)

PRODUCT_DEVICE := begonia
PRODUCT_NAME := ${ROM_NAME}_begonia
PRODUCT_BRAND := Redmi
PRODUCT_MODEL := Redmi Note 8 Pro
PRODUCT_MANUFACTURER := Xiaomi
EOF
  fi

  append_branding_once "${TARGET_MK}"

  cat <<EOF > "${DEVICE_DIR}/AndroidProducts.mk"
#
# Auto-adapted for ${ROM_NAME} (Pure AOSP 16)
#

PRODUCT_MAKEFILES := \\
    \$(LOCAL_DIR)/${ROM_NAME}_begonia.mk

COMMON_LUNCH_CHOICES := \\
    ${ROM_NAME}_begonia-bp4a-userdebug \\
    ${ROM_NAME}_begonia-bp2a-userdebug \\
    ${ROM_NAME}_begonia-userdebug
EOF

  DEVICE_MK="${DEVICE_DIR}/device.mk"
  if [ -f "${DEVICE_MK}" ]; then
    python3 - "${DEVICE_MK}" <<'PY'
import pathlib, re, sys

p = pathlib.Path(sys.argv[1])
drop_patterns = [
    r"hardware/lineage/",
    r"vendor\.lineage\.health",
    r"lineage_health",
    r"android\.hardware\.light-service\.lineage",
    r"android\.hardware\.power-service\.lineage-libperfmgr",
    r"overlay-lineage",
    r"bootable/deprecated-ota",
    r"XiaomiParts",
    r"XiaomiDolby",
    r"vendor\.lineage\.touch",
]
combined = re.compile("|".join(drop_patterns))

lines = p.read_text().splitlines()
out = []
for line in lines:
    if combined.search(line):
        if not line.rstrip().endswith("\\") and out and out[-1].rstrip().endswith("\\"):
            out[-1] = re.sub(r"\s*\\\s*$", "", out[-1])
        continue
    out.append(line)

p.write_text("\n".join(out) + "\n")
PY
  fi

  rm -rf "${DEVICE_DIR}/overlay-lineage" \
         "${DEVICE_DIR}/parts" \
         "${ROM_DIR}/hardware/xiaomi/dolby" \
         "${ROM_DIR}/hardware/xiaomi/aidl/touch"

  MTK_SEPOLICY_MK="${ROM_DIR}/device/mediatek/sepolicy_vndr/SEPolicy.mk"
  if [ -f "${MTK_SEPOLICY_MK}" ]; then
    sed -i '/device\/lineage\/sepolicy/d' "${MTK_SEPOLICY_MK}"
  fi

  for dir in hardware/xiaomi hardware/mediatek device/redmi/begonia vendor/redmi/begonia; do
    if [ -d "${ROM_DIR}/${dir}" ]; then
      find "${ROM_DIR}/${dir}" -name 'Android.bp' -exec sed -i '/"generated_kernel_headers"/d' {} +
    fi
  done

  echo "WARNING: Pure AOSP does not build TARGET_KERNEL_SOURCE inline; ensure a prebuilt kernel is configured."
else
  echo "ERROR: Unknown mode '${MODE}'. Expected 'avium', 'lineage', or 'aosp'."
  exit 1
fi

install_custom_widgets "${TARGET_MK}"

echo "==> Adaptation complete:"
cat "${DEVICE_DIR}/AndroidProducts.mk"
echo "--- ${TARGET_MK} (tail) ---"
tail -n 15 "${TARGET_MK}"

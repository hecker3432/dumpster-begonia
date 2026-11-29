#!/usr/bin/env bash
set -euo pipefail

ROM_DIR="${1:?Usage: $0 <ROM_DIR> [ROM_NAME]}"
ROM_NAME="${2:-dumpuseros}"
DEVICE_DIR="${ROM_DIR}/device/redmi/begonia"

if [ ! -d "${DEVICE_DIR}" ]; then
  echo "ERROR: Device tree not found at ${DEVICE_DIR}"
  exit 1
fi

echo "==> Adapting ${DEVICE_DIR} for ${ROM_NAME} (Pure AOSP 16)..."

# 1. Create <ROM_NAME>_begonia.mk from lineage_begonia.mk (or scratch if missing)
TARGET_MK="${DEVICE_DIR}/${ROM_NAME}_begonia.mk"
SOURCE_MK="${DEVICE_DIR}/lineage_begonia.mk"

if [ -f "${SOURCE_MK}" ]; then
  cp "${SOURCE_MK}" "${TARGET_MK}"
  # Remove LineageOS common product include and Avium/GMS-specific flags
  sed -i '/vendor\/lineage\/config\/common_full_phone\.mk/d' "${TARGET_MK}"
  sed -i '/^AVIUM_/d' "${TARGET_MK}"
  sed -i '/^WITH_GMS/d' "${TARGET_MK}"
  sed -i '/^TARGET_INCLUDE_GOOGLEIME/d' "${TARGET_MK}"
  sed -i '/^TARGET_GOOGLEIME_OVERRIDE_IME/d' "${TARGET_MK}"
  sed -i '/^TARGET_FORCE_ENABLE_BLUR/d' "${TARGET_MK}"
  sed -i '/^TARGET_USES_GSANS/d' "${TARGET_MK}"
  sed -i '/^TARGET_SUPPORTS_QUICK_TAP/d' "${TARGET_MK}"
  sed -i '/^PRODUCT_NO_CAMERA/d' "${TARGET_MK}"
  # Update PRODUCT_NAME to <ROM_NAME>_begonia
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

# Append dumpuseros branding properties
cat <<EOF >> "${TARGET_MK}"

# ${ROM_NAME} Branding
PRODUCT_SYSTEM_DEFAULT_PROPERTIES += \\
    ro.dumpuseros.device=begonia \\
    ro.dumpuseros.version=16
EOF

# 2. Update AndroidProducts.mk for <ROM_NAME>_begonia
cat <<EOF > "${DEVICE_DIR}/AndroidProducts.mk"
#
# Auto-adapted for ${ROM_NAME} (Pure AOSP 16)
#

PRODUCT_MAKEFILES := \\
    \$(LOCAL_DIR)/${ROM_NAME}_begonia.mk

COMMON_LUNCH_CHOICES := \\
    ${ROM_NAME}_begonia-bp2a-userdebug \\
    ${ROM_NAME}_begonia-bp2a-user \\
    ${ROM_NAME}_begonia-userdebug
EOF

# 3. Clean Lineage-only references in device.mk that do not exist in Pure AOSP
DEVICE_MK="${DEVICE_DIR}/device.mk"
if [ -f "${DEVICE_MK}" ]; then
  # Strip LineageOS-only namespaces, HALs, overlays, and compat libs
  sed -i '/hardware\/lineage\//d' "${DEVICE_MK}"
  sed -i '/vendor\.lineage\.health/d' "${DEVICE_MK}"
  sed -i '/lineage_health/d' "${DEVICE_MK}"
  sed -i '/android\.hardware\.light-service\.lineage/d' "${DEVICE_MK}"
  sed -i '/android\.hardware\.power-service\.lineage-libperfmgr/d' "${DEVICE_MK}"
  sed -i '/overlay-lineage/d' "${DEVICE_MK}"
  sed -i '/bootable\/deprecated-ota/d' "${DEVICE_MK}"
  sed -i '/XiaomiParts/d' "${DEVICE_MK}"
  sed -i '/XiaomiDolby/d' "${DEVICE_MK}"
  sed -i '/vendor\.lineage\.touch/d' "${DEVICE_MK}"
  # Clean up any trailing backslashes left on empty continuation blocks
  python3 -c '
import re, pathlib
p = pathlib.Path("'"${DEVICE_MK}"'")
text = p.read_text()
text = re.sub(r"\\\s*\n\s*\n", "\n\n", text)
p.write_text(text)
'
fi

# 4. Remove Lineage-only overlay and Lineage-SDK/HAL app directories if present
rm -rf "${DEVICE_DIR}/overlay-lineage" \
       "${DEVICE_DIR}/parts" \
       "${ROM_DIR}/hardware/xiaomi/dolby" \
       "${ROM_DIR}/hardware/xiaomi/aidl/touch"

# 5. Strip LineageOS-only sepolicy include from device/mediatek/sepolicy_vndr/SEPolicy.mk
MTK_SEPOLICY_MK="${ROM_DIR}/device/mediatek/sepolicy_vndr/SEPolicy.mk"
if [ -f "${MTK_SEPOLICY_MK}" ]; then
  sed -i '/device\/lineage\/sepolicy/d' "${MTK_SEPOLICY_MK}"
fi

# 6. Strip LineageOS-only generated_kernel_headers from Android.bp in hardware/xiaomi & hardware/mediatek
for dir in hardware/xiaomi hardware/mediatek device/redmi/begonia vendor/redmi/begonia; do
  if [ -d "${ROM_DIR}/${dir}" ]; then
    find "${ROM_DIR}/${dir}" -name 'Android.bp' -exec sed -i '/"generated_kernel_headers"/d' {} +
  fi
done

# 7. Print adapted files for verification
echo "==> Adaptation complete:"
cat "${DEVICE_DIR}/AndroidProducts.mk"
echo "--- ${ROM_NAME}_begonia.mk (tail) ---"
tail -n 15 "${TARGET_MK}"

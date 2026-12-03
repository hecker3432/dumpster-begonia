#
# Copyright (C) 2026 The Android Open Source Project
# Copyright (C) 2026 SebaUbuntu's TWRP device tree generator
#
# SPDX-License-Identifier: Apache-2.0
#

# Inherit from those products. Most specific first.
$(call inherit-product, $(SRC_TARGET_DIR)/product/core_64_bit.mk)
$(call inherit-product, $(SRC_TARGET_DIR)/product/full_base_telephony.mk)

# Inherit some common Omni stuff.
$(call inherit-product, vendor/omni/config/common.mk)

# Inherit from WWO_C16_OLED_PIX64 device
$(call inherit-product, device/sprd/WWO_C16_OLED_PIX64/device.mk)

PRODUCT_DEVICE := WWO_C16_OLED_PIX64
PRODUCT_NAME := omni_WWO_C16_OLED_PIX64
PRODUCT_BRAND := SPRD
PRODUCT_MODEL := FB222
PRODUCT_MANUFACTURER := sprd

PRODUCT_GMS_CLIENTID_BASE := android-lava

PRODUCT_BUILD_PROP_OVERRIDES += \
    PRIVATE_BUILD_DESC="WWO_C16_OLED_PIX64-user 9 PPR1.180610.011 20611 release-keys"

BUILD_FINGERPRINT := SPRD/WWO_C16_OLED_PIX64/WWO_C16_OLED_PIX64:9/PPR1.180610.011/20611:user/release-keys

# dumpuseros for Xiaomi Redmi Note 8 Pro (`begonia`)

Automated GitHub Actions CI/CD setup to compile **dumpuseros** (Pure AOSP Android 16) from source for **`begonia`** (MediaTek Helio G90T / `mt6785`) and publish the flashable `.zip` to **GitHub Releases**.

## Trees Used
| Path | Repository | Branch |
| --- | --- | --- |
| `device/redmi/begonia` | `WuXing90/device_redmi_begonia` | `avium-16.2` |
| `vendor/redmi/begonia` | `WuXing90/vendor_redmi_begonia` | `avium-16.2` |
| `kernel/xiaomi/mt6785` | `WuXing90/begonia_kernel_dev` | `Suzaku-bka` |
| `hardware/mediatek` | `WuXing90/hardware_mediatek` | `bka` |
| `hardware/xiaomi` | `WuXing90/hardware_xiaomi` | `lineage-23.0` |
| `device/mediatek/sepolicy_vndr` | `LineageOS/android_device_mediatek_sepolicy_vndr` | `lineage-23.2` |

---

## Setup Checklist (Before Clicking "Run workflow")

1. **Create a GitHub repository** (e.g., `dumpuseros-begonia`) and push this folder:
   ```bash
   git remote add origin https://github.com/<YOUR_USERNAME>/dumpuseros-begonia.git
   git branch -M main
   git push -u origin main
   ```
2. **Enable Workflow Write Permissions (Required for GitHub Releases):**
   - Open your repository on GitHub.
   - Go to **Settings** → **Actions** → **General**.
   - Scroll down to **Workflow permissions**.
   - Select **Read and write permissions**.
   - Click **Save**.
3. **Verify `scripts/adapt_trees.sh` is executable:**
   - The workflow runs `chmod +x` automatically, and `.gitattributes` enforces LF line endings.
4. **Trigger the Build:**
   - Go to the **Actions** tab → **Build dumpuseros for begonia**.
   - Click **Run workflow** → choose `aosp_branch` (default `android-16.0.0_r1`) and `build_type` (`userdebug`), then click **Run workflow**.

---

## Important Note on Free GitHub Runner Limits
This workflow includes all four requested mitigations (`slimhub_actions` + manual cleanup, 16GB `/swapfile`, shallow `--depth=1` single-branch sync, and `rm -rf .repo` before compilation, with `timeout-minutes: 360`).

However, note that **Pure AOSP Android 16** is significantly larger than older Android versions: if `m otapackage` hits the ~84GB SSD ceiling or the 6-hour wall-clock limit during a cold build on a free `ubuntu-22.04` runner, switching to a **self-hosted runner** (or **Crave.io**) with 250GB+ disk is the drop-in fix using the exact same `adapt_trees.sh` script.

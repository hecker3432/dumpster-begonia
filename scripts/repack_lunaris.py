#!/usr/bin/env python3
"""
Clean Linux EROFS repack script for Lunaris-AOSP (begonia) -> Dumpuseros.

Fixes the bootloop bugs in the original repack_rom.py:
  1. Preserves POSIX permissions/UID/GID/symlinks by extracting and repacking
     inside a Linux filesystem (never NTFS) using fsck.erofs + mkfs.erofs.
  2. Merges plat_file_contexts + system_ext_file_contexts + product_file_contexts
     instead of passing plat_file_contexts alone.
  3. Bundles only verified standalone APKs (OnePlusWallpaper, Oplus13R_3, and
     optional prebuilt DumpuserosWidgets.apk) without mismatched static RRO overlays.
  4. Validates dynamic_partitions_op_list total size <= 5364514816 bytes.
"""

import argparse
import os
import pathlib
import re
import shutil
import subprocess
import sys
import urllib.request


SDAT2IMG_URL = "https://raw.githubusercontent.com/xpirt/sdat2img/master/sdat2img.py"
IMG2SDAT_BASE = "https://raw.githubusercontent.com/xpirt/img2sdat/master"
IMG2SDAT_FILES = ["img2sdat.py", "blockimgdiff.py", "common.py", "rangelib.py", "sparse_img.py"]
MAX_DYNAMIC_GROUP_BYTES = 5364514816


def run(cmd, cwd=None):
    print("+", " ".join(cmd) if isinstance(cmd, list) else cmd)
    subprocess.check_call(cmd, cwd=cwd)


def ensure_tools(tools_dir: pathlib.Path):
    for tool in ["brotli", "simg2img", "img2simg", "mkfs.erofs", "fsck.erofs", "zip", "unzip"]:
        if shutil.which(tool) is None:
            raise SystemExit(
                f"ERROR: Missing required tool '{tool}'. "
                "Install with: sudo pacman -S --needed erofs-utils zip android-tools brotli unzip"
            )

    sdat2img_dir = tools_dir / "sdat2img"
    img2sdat_dir = tools_dir / "img2sdat"
    sdat2img_dir.mkdir(parents=True, exist_ok=True)
    img2sdat_dir.mkdir(parents=True, exist_ok=True)

    sdat2img_py = sdat2img_dir / "sdat2img.py"
    if not sdat2img_py.exists():
        print(f"Downloading {SDAT2IMG_URL}...")
        urllib.request.urlretrieve(SDAT2IMG_URL, sdat2img_py)

    for fname in IMG2SDAT_FILES:
        dst = img2sdat_dir / fname
        if not dst.exists():
            url = f"{IMG2SDAT_BASE}/{fname}"
            print(f"Downloading {url}...")
            urllib.request.urlretrieve(url, dst)

    return sdat2img_py, img2sdat_dir / "img2sdat.py"


def check_posix_fs(path: pathlib.Path):
    out = subprocess.check_output(["df", "-T", str(path)], text=True)
    fs_type = out.splitlines()[1].split()[1]
    if fs_type in {"ntfs", "ntfs3", "fuseblk", "vfat", "exfat", "tmpfs"}:
        raise SystemExit(
            f"ERROR: Work directory '{path}' is on '{fs_type}'. "
            "Use a Linux ext4/btrfs directory (e.g. ~/rom_repack) to preserve permissions/symlinks."
        )


def install_apk(product_dir: pathlib.Path, src: pathlib.Path, rel_dir: str, apk_name: str):
    if not src.exists():
        print(f"Skipping missing APK: {src}")
        return
    dst_dir = product_dir / rel_dir
    dst_dir.mkdir(parents=True, exist_ok=True)
    os.chmod(dst_dir, 0o755)
    dst = dst_dir / apk_name
    shutil.copy2(src, dst)
    os.chmod(dst, 0o644)
    os.chown(dst_dir, 0, 0)
    os.chown(dst, 0, 0)
    print(f"Installed {dst}")


def unpack_dat_br(zip_dir: pathlib.Path, out_img_dir: pathlib.Path, sdat2img_py: pathlib.Path, part: str):
    br = zip_dir / f"{part}.new.dat.br"
    tr = zip_dir / f"{part}.transfer.list"
    if not br.exists() or not tr.exists():
        raise SystemExit(f"ERROR: Missing {br} or {tr}")
    dat = out_img_dir / f"{part}.new.dat"
    img = out_img_dir / f"{part}.img"
    run(["brotli", "-d", "-f", str(br), "-o", str(dat)])
    run([sys.executable, str(sdat2img_py), str(tr), str(dat), str(img)])
    dat.unlink(missing_ok=True)
    return img


def merge_file_contexts(extract_dirs: list[pathlib.Path], out_fc: pathlib.Path):
    candidates = [
        extract_dirs[0] / "system/etc/selinux/plat_file_contexts",
        extract_dirs[1] / "etc/selinux/system_ext_file_contexts",
        extract_dirs[2] / "etc/selinux/product_file_contexts",
    ]
    lines = []
    for c in candidates:
        if c.exists():
            print(f"Including file_contexts: {c}")
            lines.extend(c.read_text(errors="ignore").splitlines())
    if not lines:
        raise SystemExit("ERROR: Could not find plat_file_contexts or product_file_contexts!")
    out_fc.write_text("\n".join(lines) + "\n")


def update_build_prop(product_dir: pathlib.Path):
    bp = product_dir / "etc/build.prop"
    if not bp.exists():
        print("WARNING: product/etc/build.prop not found, skipping branding.")
        return
    text = bp.read_text()
    replacements = {
        "ro.build.display.id=": "ro.build.display.id=Dumpuseros 1.0 (Lunaris-Repack)",
        "ro.lunaris.display.version=": "ro.lunaris.display.version=Dumpuseros-1.0",
        "ro.lunaris.build.version=": "ro.lunaris.build.version=1.0-Dumpuseros",
    }
    out_lines = []
    for line in text.splitlines():
        for prefix, repl in replacements.items():
            if line.startswith(prefix):
                out_lines.append(repl)
                break
        else:
            out_lines.append(line)
    if "ro.dumpuseros.version=" not in text:
        out_lines.append("ro.dumpuseros.version=1.0")
    bp.write_text("\n".join(out_lines) + "\n")
    os.chmod(bp, 0o644)


def update_op_list(op_list_path: pathlib.Path, new_product_size: int):
    txt = op_list_path.read_text()
    new_txt = re.sub(r"resize product \d+", f"resize product {new_product_size}", txt)
    sizes = [int(m) for m in re.findall(r"resize \S+ (\d+)", new_txt)]
    total = sum(sizes)
    print(f"Dynamic partitions total: {total} / {MAX_DYNAMIC_GROUP_BYTES} bytes")
    if total > MAX_DYNAMIC_GROUP_BYTES:
        raise SystemExit(
            f"ERROR: Dynamic partitions total ({total}) exceeds xiaomi_dynamic_partitions limit ({MAX_DYNAMIC_GROUP_BYTES})!"
        )
    op_list_path.write_text(new_txt)


def real_user_home() -> pathlib.Path:
    sudo_user = os.environ.get("SUDO_USER")
    if sudo_user:
        return pathlib.Path(os.path.expanduser(f"~{sudo_user}"))
    return pathlib.Path.home()


def main():
    user_home = real_user_home()
    parser = argparse.ArgumentParser(description="Repack Lunaris-AOSP for begonia cleanly on Linux")
    parser.add_argument("--zip-dir", default="/run/media/harshit/Mygamea/rom_work/lunaris_zip",
                        help="Unpacked Lunaris ROM zip directory or path to .zip")
    parser.add_argument("--work-dir", default=str(user_home / "rom_repack"),
                        help="POSIX Linux working directory (ext4/btrfs)")
    parser.add_argument("--extra-apks-dir", default=str(user_home / "coloros_extract"),
                        help="Directory containing OnePlusWallpaper.apk / Oplus13R_3.apk")
    parser.add_argument("--widgets-apk", default="",
                        help="Optional prebuilt DumpuserosWidgets.apk path")
    parser.add_argument("--output", default="/run/media/harshit/Mygamea/Dumpuseros-1.0-LunarisRepack-begonia.zip",
                        help="Output flashable ZIP path")
    args = parser.parse_args()

    if os.geteuid() != 0:
        raise SystemExit("ERROR: Run with sudo so fsck.erofs/mkfs.erofs preserve root UID/GID and file permissions.")

    work_dir = pathlib.Path(args.work_dir).resolve()
    work_dir.mkdir(parents=True, exist_ok=True)
    check_posix_fs(work_dir)

    sdat2img_py, img2sdat_py = ensure_tools(work_dir / "tools")

    zip_src = pathlib.Path(args.zip_dir).resolve()
    stage_dir = work_dir / "rom_stage"
    if stage_dir.exists():
        shutil.rmtree(stage_dir)

    if zip_src.is_file() and zip_src.suffix == ".zip":
        stage_dir.mkdir(parents=True)
        run(["unzip", "-q", str(zip_src), "-d", str(stage_dir)])
    elif zip_src.is_dir():
        shutil.copytree(zip_src, stage_dir)
    else:
        raise SystemExit(f"ERROR: Invalid --zip-dir: {zip_src}")

    img_dir = work_dir / "images"
    extract_root = work_dir / "extracted"
    for d in (img_dir, extract_root):
        if d.exists():
            shutil.rmtree(d)
        d.mkdir(parents=True)

    sys_dir = extract_root / "system"
    ext_dir = extract_root / "system_ext"
    prod_dir = extract_root / "product"

    for part, target in [("system", sys_dir), ("system_ext", ext_dir), ("product", prod_dir)]:
        img = unpack_dat_br(stage_dir, img_dir, sdat2img_py, part)
        target.mkdir(parents=True, exist_ok=True)
        run(["fsck.erofs", f"--extract={target}", str(img)])

    merged_fc = work_dir / "merged_file_contexts"
    merge_file_contexts([sys_dir, ext_dir, prod_dir], merged_fc)

    extra_dir = pathlib.Path(args.extra_apks_dir)
    install_apk(prod_dir, extra_dir / "OnePlusWallpaper.apk", "app/OnePlusWallpaper", "OnePlusWallpaper.apk")
    install_apk(prod_dir, extra_dir / "Oplus13R_3.apk", "app/Oplus13R_3", "Oplus13R_3.apk")
    if args.widgets_apk:
        install_apk(prod_dir, pathlib.Path(args.widgets_apk), "app/DumpuserosWidgets", "DumpuserosWidgets.apk")

    update_build_prop(prod_dir)

    prod_new_img = img_dir / "product_new.img"
    run([
        "mkfs.erofs",
        "-zlz4hc",
        "--mount-point=/product",
        f"--file-contexts={merged_fc}",
        str(prod_new_img),
        str(prod_dir),
    ])
    new_size = prod_new_img.stat().st_size

    prod_sparse = img_dir / "product_new.sparse.img"
    sdat_out = work_dir / "sdat_out"
    sdat_out.mkdir(parents=True, exist_ok=True)
    run(["img2simg", str(prod_new_img), str(prod_sparse)])
    run([sys.executable, str(img2sdat_py), str(prod_sparse), "-o", str(sdat_out), "-v", "4", "-p", "product"])
    run(["brotli", "-q", "6", "-f", str(sdat_out / "product.new.dat"), "-o", str(stage_dir / "product.new.dat.br")])
    (sdat_out / "product.new.dat").unlink(missing_ok=True)
    shutil.copy2(sdat_out / "product.transfer.list", stage_dir / "product.transfer.list")
    (stage_dir / "product.patch.dat").write_bytes(b"")

    update_op_list(stage_dir / "dynamic_partitions_op_list", new_size)

    out_zip = pathlib.Path(args.output).resolve()
    out_zip.unlink(missing_ok=True)
    run(["zip", "-r", "-q", str(out_zip), "."], cwd=stage_dir)
    print(f"DONE! Flashable ROM created at: {out_zip} ({out_zip.stat().st_size / (1024**3):.2f} GiB)")


if __name__ == "__main__":
    main()

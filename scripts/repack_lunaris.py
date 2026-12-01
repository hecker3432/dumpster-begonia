#!/usr/bin/env python3
"""
Clean Linux EROFS repack script for Lunaris-AOSP (begonia) -> Dumpuseros.

Fixes the bootloop bugs in the original repack_rom.py and handles upstream
erofs-utils (without --file-contexts) cleanly:
  1. Unpacks product.img on a POSIX Linux filesystem (ext4/btrfs, never NTFS).
  2. Extracts product.img with `fsck.erofs --xattrs` so every existing file,
     directory, and symlink keeps its exact UID/GID, mode, and security.selinux xattr.
  3. Copies the exact security.selinux xattr bytes from an existing product app/dir
     onto newly added standalone APKs (OnePlusWallpaper, Oplus13R_3, DumpuserosWidgets).
  4. Repacks with `mkfs.erofs -zlz4 --mount-point=/product` (matching Lunaris EROFS)
     and verifies xattrs are present in product_new.img via dump.erofs.
  5. Validates dynamic_partitions_op_list total size <= 5364514816 bytes.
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


def run(cmd, cwd=None, capture=False):
    print("+", " ".join(cmd) if isinstance(cmd, list) else cmd)
    if capture:
        return subprocess.check_output(cmd, cwd=cwd, text=True)
    subprocess.check_call(cmd, cwd=cwd)
    return ""


def real_user_home() -> pathlib.Path:
    sudo_user = os.environ.get("SUDO_USER")
    if sudo_user:
        return pathlib.Path(os.path.expanduser(f"~{sudo_user}"))
    return pathlib.Path.home()


def ensure_tools(tools_dir: pathlib.Path):
    for tool in ["brotli", "simg2img", "img2simg", "mkfs.erofs", "fsck.erofs", "dump.erofs", "zip", "unzip"]:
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

    common_py = img2sdat_dir / "common.py"
    if common_py.exists():
        text = common_py.read_text()
        if "import imp\n" in text:
            common_py.write_text(text.replace("import imp\n", "import importlib as imp\n", 1))
            print("Patched img2sdat/common.py for Python 3.12+ (removed deprecated imp import)")

    return sdat2img_py, img2sdat_dir / "img2sdat.py"


def check_posix_fs(path: pathlib.Path):
    out = subprocess.check_output(["df", "-T", str(path)], text=True)
    fs_type = out.splitlines()[1].split()[1]
    if fs_type in {"ntfs", "ntfs3", "fuseblk", "vfat", "exfat", "tmpfs"}:
        raise SystemExit(
            f"ERROR: Work directory '{path}' is on '{fs_type}'. "
            "Use a Linux ext4/btrfs directory (e.g. ~/rom_repack) to preserve permissions/symlinks/xattrs."
        )


def detect_product_selinux_label(product_dir: pathlib.Path) -> bytes:
    """Read the exact security.selinux xattr bytes from an existing file in /product."""
    for candidate in [
        product_dir / "etc/build.prop",
        product_dir / "app",
    ]:
        if candidate.exists():
            try:
                val = os.getxattr(candidate, "security.selinux", follow_symlinks=False)
                if val:
                    print(f"Detected security.selinux xattr from {candidate}: {val!r}")
                    return val
            except OSError:
                pass
    for p in (product_dir / "app").rglob("*.apk"):
        try:
            val = os.getxattr(p, "security.selinux", follow_symlinks=False)
            if val:
                print(f"Detected security.selinux xattr from {p}: {val!r}")
                return val
        except OSError:
            pass
    raise SystemExit(
        "ERROR: Extracted product files are missing security.selinux xattrs. "
        "Ensure fsck.erofs --xattrs succeeded on a POSIX filesystem."
    )


def install_apk(product_dir: pathlib.Path, src: pathlib.Path, rel_dir: str, apk_name: str, selinux_label: bytes):
    if not src.exists():
        print(f"Skipping missing APK: {src}")
        return
    dst_dir = product_dir / rel_dir
    dst_dir.mkdir(parents=True, exist_ok=True)
    os.chmod(dst_dir, 0o755)
    os.chown(dst_dir, 0, 0)
    os.setxattr(dst_dir, "security.selinux", selinux_label, follow_symlinks=False)

    dst = dst_dir / apk_name
    shutil.copy2(src, dst)
    os.chmod(dst, 0o644)
    os.chown(dst, 0, 0)
    os.setxattr(dst, "security.selinux", selinux_label, follow_symlinks=False)
    print(f"Installed {dst} with security.selinux={selinux_label!r}")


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


def update_build_prop(product_dir: pathlib.Path, version: str):
    bp = product_dir / "etc/build.prop"
    if not bp.exists():
        print("WARNING: product/etc/build.prop not found, skipping branding.")
        return
    st = bp.stat()
    try:
        old_xattr = os.getxattr(bp, "security.selinux", follow_symlinks=False)
    except OSError:
        old_xattr = None

    text = bp.read_text()
    replacements = {
        "ro.build.display.id=": f"ro.build.display.id=Dumpuseros {version}",
        "ro.lunaris.display.version=": f"ro.lunaris.display.version=Dumpuseros-{version}",
        "ro.lunaris.build.version=": f"ro.lunaris.build.version={version}-Dumpuseros",
        "ro.dumpuseros.version=": f"ro.dumpuseros.version={version}",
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
        out_lines.append(f"ro.dumpuseros.version={version}")
    bp.write_text("\n".join(out_lines) + "\n")
    os.chmod(bp, st.st_mode & 0o7777)
    os.chown(bp, st.st_uid, st.st_gid)
    if old_xattr:
        os.setxattr(bp, "security.selinux", old_xattr, follow_symlinks=False)


def install_bootanim(product_dir: pathlib.Path, bootanim_zip: pathlib.Path, fallback_label: bytes):
    if not bootanim_zip.exists():
        raise SystemExit(f"ERROR: Bootanimation zip not found: {bootanim_zip}")
    dst = product_dir / "media/bootanimation.zip"
    dst.parent.mkdir(parents=True, exist_ok=True)
    xattr_val = fallback_label
    if dst.exists():
        try:
            xattr_val = os.getxattr(dst, "security.selinux", follow_symlinks=False)
        except OSError:
            pass
    shutil.copy2(bootanim_zip, dst)
    os.chmod(dst, 0o644)
    os.chown(dst, 0, 0)
    os.setxattr(dst, "security.selinux", xattr_val, follow_symlinks=False)
    print(f"Installed {dst} with security.selinux={xattr_val!r}")


def verify_erofs_xattrs(img_path: pathlib.Path, sample_paths: list[str]):
    for p in sample_paths:
        out = run(["dump.erofs", "-e", f"--path={p}", str(img_path)], capture=True)
        m = re.search(r"Xattr size:\s*(\d+)", out)
        xattr_sz = int(m.group(1)) if m else 0
        print(f"Verified {p} -> Xattr size: {xattr_sz}")
        if xattr_sz <= 0:
            raise SystemExit(f"ERROR: {p} in {img_path} has Xattr size {xattr_sz} (missing SELinux xattrs)!")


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
    parser.add_argument("--overlay-apk", default="",
                        help="Optional prebuilt RRO overlay APK path (installed to /product/overlay/)")
    parser.add_argument("--bootanim", default="",
                        help="Optional custom bootanimation.zip path (installed to /product/media/bootanimation.zip)")
    parser.add_argument("--version", default="1.1",
                        help="Dumpuseros version tag for build.prop (default: 1.1)")
    parser.add_argument("--output", default="/run/media/harshit/Mygamea/Dumpuseros-1.1-begonia-UNOFFICIAL.zip",
                        help="Output flashable ZIP path")
    parser.add_argument("--clean", action="store_true",
                        help="Force re-unpacking product.img from product.new.dat.br")
    args = parser.parse_args()

    if os.geteuid() != 0:
        raise SystemExit("ERROR: Run with sudo so fsck.erofs/mkfs.erofs preserve root UID/GID and SELinux xattrs.")

    work_dir = pathlib.Path(args.work_dir).resolve()
    work_dir.mkdir(parents=True, exist_ok=True)
    check_posix_fs(work_dir)

    sdat2img_py, img2sdat_py = ensure_tools(work_dir / "tools")

    zip_src = pathlib.Path(args.zip_dir).resolve()
    stage_dir = work_dir / "rom_stage"
    if args.clean or not (stage_dir / "dynamic_partitions_op_list").exists():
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
    img_dir.mkdir(parents=True, exist_ok=True)
    prod_img = img_dir / "product.img"
    if args.clean or not prod_img.exists():
        prod_img = unpack_dat_br(stage_dir, img_dir, sdat2img_py, "product")

    prod_dir = work_dir / "extracted/product"
    if prod_dir.exists():
        shutil.rmtree(prod_dir)
    prod_dir.mkdir(parents=True, exist_ok=True)

    run(["fsck.erofs", f"--extract={prod_dir}", "--xattrs", "--force", str(prod_img)])
    selinux_label = detect_product_selinux_label(prod_dir)

    extra_dir = pathlib.Path(args.extra_apks_dir)
    installed_samples = ["/etc/build.prop"]
    for src_name, rel_dir, apk_name in [
        ("OnePlusWallpaper.apk", "app/OnePlusWallpaper", "OnePlusWallpaper.apk"),
        ("Oplus13R_3.apk", "app/Oplus13R_3", "Oplus13R_3.apk"),
    ]:
        src = extra_dir / src_name
        if src.exists():
            install_apk(prod_dir, src, rel_dir, apk_name, selinux_label)
            installed_samples.append(f"/{rel_dir}/{apk_name}")

    if args.widgets_apk and pathlib.Path(args.widgets_apk).exists():
        install_apk(prod_dir, pathlib.Path(args.widgets_apk), "app/DumpuserosWidgets", "DumpuserosWidgets.apk", selinux_label)
        installed_samples.append("/app/DumpuserosWidgets/DumpuserosWidgets.apk")

    if args.overlay_apk and pathlib.Path(args.overlay_apk).exists():
        ov_src = pathlib.Path(args.overlay_apk)
        ov_name = ov_src.stem
        install_apk(prod_dir, ov_src, f"overlay/{ov_name}", ov_src.name, selinux_label)
        installed_samples.append(f"/overlay/{ov_name}/{ov_src.name}")

    if args.bootanim:
        install_bootanim(prod_dir, pathlib.Path(args.bootanim), selinux_label)
        installed_samples.append("/media/bootanimation.zip")

    update_build_prop(prod_dir, args.version)

    prod_new_img = img_dir / "product_new.img"
    prod_new_img.unlink(missing_ok=True)
    run([
        "mkfs.erofs",
        "-zlz4",
        "--mount-point=/product",
        "-T", "1230768000",
        str(prod_new_img),
        str(prod_dir),
    ])
    verify_erofs_xattrs(prod_new_img, installed_samples)
    new_size = prod_new_img.stat().st_size

    prod_sparse = img_dir / "product_new.sparse.img"
    prod_sparse.unlink(missing_ok=True)
    sdat_out = work_dir / "sdat_out"
    if sdat_out.exists():
        shutil.rmtree(sdat_out)
    sdat_out.mkdir(parents=True, exist_ok=True)
    run(["img2simg", str(prod_new_img), str(prod_sparse)])
    run([sys.executable, str(img2sdat_py), str(prod_sparse), "-o", str(sdat_out), "-v", "4", "-p", "product"])
    prod_sparse.unlink(missing_ok=True)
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

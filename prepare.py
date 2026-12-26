# 停哪啦（TingNaLa） · © 2026 wh7788a · https://github.com/wh7788a/TingNaLa
# 仅限个人非商业使用，须保留并显示来源。详见 LICENSE。
"""Fetch the Windows toolchain into a project-local cache."""
from pathlib import Path
import os, subprocess, secrets, zipfile, hashlib, re
root=Path(__file__).resolve().parent
cache=root.parent/'.install-cache'/'parking'
cache.mkdir(exist_ok=True,parents=True)
def fetch(url,dest):
    dest.parent.mkdir(exist_ok=True,parents=True)
    if not dest.exists():
        part=dest.with_suffix('.partial')
        subprocess.run(['curl.exe','-fLsS','--retry','2',url,'-o',str(part)],check=True)
        part.replace(dest)
for archive,folder,url in [
    ('amazon.zip','jdk17.0.21_1','https://corretto.aws/downloads/resources/17.0.21.11.1/amazon-corretto-17.0.21.11.1-windows-x64-jdk.zip'),
    ('tools.zip','android-15','https://dl.google.com/android/repository/build-tools_r35_windows.zip'),
    ('platform.zip','android-35','https://dl.google.com/android/repository/platform-35_r02.zip')]:
    if (cache/folder).is_dir():continue
    if archive=='amazon.zip':url='https://corretto.aws/downloads/latest/amazon-corretto-17-x64-windows-jdk.zip'
    fetch(url,cache/archive)
    with zipfile.ZipFile(cache/archive) as f:
        f.extractall(cache)
        if archive=='amazon.zip' and not (cache/folder).exists():
            (cache/f.namelist()[0].split('/')[0]).rename(cache/folder)
for dest,url in re.findall('output = "([^"]+)"\\s+url = "([^"]+)"',(root/'dependencies.txt').read_text()):
    fetch(url,root/dest if dest.startswith('lib/') else cache/dest)
fetch('https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.9.35/r8-8.9.35.jar',cache/'r8.jar')
for path,digest in [(root/'lib/amap.jar','4a3bf1c9863a8853908cb8a5c9d0bf274d894dc3affcf0e38009402c8c2387a6'),
                    (cache/'r8.jar','204b2fc2b0f4e888dc0ef748b58090def1bf4185068d36abbb94841dbc7107a8')]:
    if hashlib.sha256(path.read_bytes()).hexdigest()!=digest:raise ValueError(path)
private=root/'private'
private.mkdir(exist_ok=True)
key=private/'release.p12'
pw=private/'signing.txt'
if not key.exists():
    if not pw.exists():pw.write_text(secrets.token_hex(32),encoding='ascii')
    subprocess.run([cache/'jdk17.0.21_1/bin/keytool.exe','-genkeypair','-alias','parking','-keyalg','RSA','-keysize','3072','-keystore',key,'-storetype','PKCS12','-storepass:file',pw,'-validity','15000','-dname','CN=Personal Android'],check=True)


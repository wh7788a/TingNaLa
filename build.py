# 停哪啦（TingNaLa） · © 2026 wh7788a · https://github.com/wh7788a/TingNaLa
# 仅限个人非商业使用，须保留并显示来源。详见 LICENSE。
"""Build the Android package locally on Windows with the pinned toolchain."""
from pathlib import Path
import os, subprocess, shutil, sys
from zipfile import ZipFile, ZIP_DEFLATED
root=Path(__file__).resolve().parent
os.chdir(root)
tools=root.parent/'.install-cache'/'parking'
jdk=tools/'jdk17.0.21_1'/'bin'
bt=tools/'android-15'
sdk=tools/'android-35'/'android.jar'
k=tools/'kotlin'
java=jdk/'java.exe'
def run(*args):
    subprocess.run([str(a) for a in args],check=True)
out=Path('build')
(out/'dex').mkdir(exist_ok=True,parents=True)
aapt=bt/'aapt2.exe'
run(aapt,'compile','--dir','res','-o','build/compiled.zip')
run(aapt,'link','-o','build/base.apk','--manifest','AndroidManifest.xml','-I',sdk,'build/compiled.zip')
run(java,'-cp',k/'*','org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-jvm-target','1.8','-classpath',f'{sdk};lib/amap.jar;{k}/kotlin-stdlib.jar','-d','build/app.jar','src')
run(java,'-Xmx3g','-cp',tools/'r8.jar','com.android.tools.r8.D8','--release','--min-api','26','--lib',sdk,'--output','build/dex','build/app.jar','lib/amap.jar',k/'kotlin-stdlib.jar',k/'annotations.jar')
signer=bt/'lib/apksigner.jar'
for name in ['parking','emulator'] if '--test' in sys.argv else ['parking']:
    raw=out/(name+'-raw.apk')
    shutil.copyfile('build/base.apk',raw)
    with ZipFile('lib/amap.jar') as source, ZipFile(raw,'a',compression=ZIP_DEFLATED) as apk:
        apk.write('LICENSE','assets/tingnala/LICENSE.txt')
        for item in source.namelist():
            if not item.endswith('/') and (item.startswith('assets/') or (name=='parking' and item.startswith('lib/'))):
                apk.writestr(item,source.read(item))
        for dex in Path('build/dex').glob('classes*.dex'):
            apk.write(dex,dex.name)
    target=out/(name+'.apk')
    run(bt/'zipalign.exe','-f','-P','16','4',raw,'build/aligned.apk')
    run(java,'-jar',signer,'sign','--ks','private/release.p12','--ks-pass','file:private/signing.txt','--out',target,'build/aligned.apk')
    run(java,'-jar',signer,'verify','--verbose','--print-certs',target)
    if name=='parking':
        (root.parent/'output').mkdir(exist_ok=True)
        shutil.copyfile(target,root.parent/'output'/'停哪啦-1.1.2.apk')


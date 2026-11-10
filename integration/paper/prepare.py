#!/usr/bin/env python3
"""Fetch the pinned official Paper binary and compile the isolated test-only fixture."""
import hashlib, json, os, pathlib, subprocess, sys
root=pathlib.Path(__file__).resolve().parents[2]
work=root/'build/paper-fixture'; work.mkdir(parents=True,exist_ok=True)
sha='ef3dbc68b013deafdbbee3bebf1ba351671ebcda94a8f136809b7532d5ba2fe1'
metadata=work/'paper-build-135.json'
if not metadata.exists():
    subprocess.run(['curl','-fLsS','--max-time','30','https://fill.papermc.io/v3/projects/paper/versions/26.2/builds/135','-o',str(metadata)],check=True)
published=json.loads(metadata.read_text())
if published['id']!=135 or published['downloads']['server:default']['checksums']['sha256']!=sha:
    sys.exit('Published Paper metadata does not match the pinned build/checksum')
jar=work/'paper-26.2-135.jar'
if not jar.exists():
    subprocess.run(['curl','-fLsS','--max-time','120',f'https://fill-data.papermc.io/v1/objects/{sha}/paper-26.2-135.jar','-o',str(jar)],check=True)
if hashlib.sha256(jar.read_bytes()).hexdigest()!=sha: sys.exit('Official Paper checksum mismatch')
java=pathlib.Path(os.environ['JAVA_HOME'])/'bin'
subprocess.run([str(java/'java'),'-Dpaperclip.patchonly=true','-jar',jar.name],cwd=work,check=True)
classes=work/'fixture-classes'; classes.mkdir(exist_ok=True)
cp=os.pathsep.join(str(p) for p in [work/'versions/26.2/paper-26.2.jar',*sorted((work/'libraries').rglob('*.jar'))])
subprocess.run([str(java/'javac'),'-proc:none','-cp',cp,'-d',str(classes),str(root/'integration/paper/ShieldFixture.java')],check=True)
(classes/'plugin.yml').write_text('name: ShieldFixture\nversion: 1\nmain: fixture.ShieldFixture\napi-version: \'26.2\'\n')
subprocess.run([str(java/'jar'),'--create','--file',str(work/'shield-fixture.jar'),'-C',str(classes),'.'],check=True)
(work/'paper.sha256').write_text(sha+'  paper-26.2-135.jar\n')
print('Verified Paper 26.2 build 135; test fixture compiled (never included in production JAR).')

import zipfile, os, sys

base = 'F:/CnkdToHPS/HPSToCnkd'
out = os.path.join(base, 'build', 'libs', 'HPSToCnkd-1.0.0.jar')
deps = [
    os.path.join(base, 'libs', 'byte-buddy-1.14.14.jar'),
    os.path.join(base, 'libs', 'byte-buddy-agent-1.14.14.jar'),
    os.path.join(base, 'libs', 'gson-2.10.1.jar'),
]
classes_root = os.path.join(base, 'build', 'classes', 'hpstocnkd')
assert os.path.isdir(classes_root), 'no compiled classes under ' + classes_root

seen = set()
count = 0
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as z:
    z.write(os.path.join(base, 'META-INF', 'MANIFEST.MF'), 'META-INF/MANIFEST.MF')
    seen.add('META-INF/MANIFEST.MF'); count += 1
    for root, _, files in os.walk(classes_root):
        for f in sorted(files):
            p = os.path.join(root, f)
            rel = 'hpstocnkd/' + os.path.relpath(p, classes_root).replace(os.sep, '/')
            if rel in seen:
                continue
            z.write(p, rel); seen.add(rel); count += 1
    for dep in deps:
        with zipfile.ZipFile(dep) as dz:
            for name in dz.namelist():
                if name.endswith('/'):
                    continue
                if name == 'META-INF/MANIFEST.MF':
                    continue
                if name.startswith('META-INF/') and name.endswith(('.SF', '.RSA', '.DSA')):
                    continue
                if name in seen:
                    continue
                z.writestr(name, dz.read(name)); seen.add(name); count += 1

print('wrote', count, 'entries to', out)
z = zipfile.ZipFile(out)
n = set(z.namelist())
for k in ['META-INF/MANIFEST.MF', 'hpstocnkd/AgentMain.class',
          'net/bytebuddy/agent/builder/AgentBuilder.class',
          'net/bytebuddy/agent/ByteBuddyAgent.class', 'com/google/gson/Gson.class']:
    print(('OK      ' if k in n else 'MISSING ') + k)
print('total entries:', len(n))

import sys, zipfile, struct
apk=zipfile.ZipFile(sys.argv[1])
assert apk.testzip() is None
defs=set()
refs=set()
for name in apk.namelist():
    if not name.endswith(".dex"):continue
    data=apk.read(name)
    def word(i):return struct.unpack_from("<I",data,i)[0]
    def string(i):
        start=word(word(60)+4*i)
        while data[start]&128:start+=1
        return data[start+1:data.index(b'\0',start+1)].decode("utf8","replace")
    names=[string(word(word(68)+4*i)) for i in range(word(64))]
    refs.update(names)
    for i in range(word(96)):
        cls=names[word(word(100)+32*i)]
        assert cls not in defs,cls
        defs.add(cls)
assert all(f'Lcom/mediaassistant/app/{c};' in defs for c in ('MainActivity','Playback','Shade','ShadeTile'))
print(len(defs),'unique classes')
missing=[t for t in refs-defs if t.startswith(('Landroidx/','Lkotlin','Lcom/mediaassistant'))]
print(len(missing),'unresolved library types',[x for x in missing if 'window/' not in x])

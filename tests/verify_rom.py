"""Read-only contract verification against MiuiSystemUI.apk from the target ROM.
Uses Python 3.10+ and aapt2 from Android SDK Build Tools on PATH.
"""
import hashlib, pathlib, re, struct, subprocess, sys, zipfile

def require(condition, message):
    if not condition:
        raise RuntimeError(message)

base = "Lcom/android/systemui/statusbar/"
host = base+"views/MiuiStatusIconContainer;"
mobile = base+"pipeline/mobile/ui/view/ModernStatusBarMobileView;"
parent = base+"pipeline/shared/ui/view/ModernStatusBarView;"
display = base+"StatusIconDisplayable;"
native = base+"pipeline/mobile/ui/view/ModernStatusBarStackedMobileView;"
wanted = {
    host: {"_layoutFrom:I", "ignoredSlots:Ljava/util/List;", "onMeasure(II)V"},
    mobile: {"subId:I"},
    parent: {"iconVisibleState:I"},
    display: {"isIconVisible()Z", "getRemoveFlag()Z", "isIconBlocked()Z"}
}

def read_dex(d):
    # Standard Android DEX. Resolve declarations, not just references in the string pool.
    def u32(at): return struct.unpack_from("<I", d, at)[0]
    def u16(at): return struct.unpack_from("<H", d, at)[0]
    def uint(at):
        v = 0
        for i in range(5):
            b = d[at+i]
            v |= (b & 127) << (i*7)
            if b < 128: return v, at+i+1
        raise ValueError("Bad ULEB128")
    def string(i):
        _, a = uint(u32(strings+i*4))
        return d[a:d.index(b"\0",a)].decode("utf-8","replace")
    def typ(i): return string(u32(types+i*4))
    def signature(i):
        ptr = protos+i*12
        out, args = u32(ptr+4), u32(ptr+8)
        names = [] if not args else [typ(u16(args+4+j*2)) for j in range(u32(args))]
        return "("+''.join(names)+")"+typ(out)
    require(d.startswith(b"dex\n0"),"Unexpected DEX format")
    strings,types,protos,fields,methods,classes = [u32(pos) for pos in range(60,101,8)]
    for i in range(u32(96)):
        p = classes+32*i
        cls = typ(u32(p))
        if cls == native: yield cls,set()
        if cls not in wanted: continue
        if cls == mobile: require(typ(u32(p+8))==parent,"Mobile class parent changed")
        off = u32(p+24)
        sizes, names = [], set()
        for _ in range(4):
            n, off = uint(off)
            sizes.append(n)
        for j,n in enumerate(sizes):
            idx = 0
            for _ in range(n):
                diff,off = uint(off)
                flags,off = uint(off)
                idx += diff
                if j>=2: _,off = uint(off)
                if not flags&1: continue
                ptr = (fields if j<2 else methods)+idx*8
                t = u16(ptr+2)
                names.add(string(u32(ptr+4))+(":"+typ(t) if j<2 else signature(t)))
        yield cls,names

apk = pathlib.Path(sys.argv[1])
print("MiuiSystemUI.apk SHA-256",hashlib.sha256(apk.read_bytes()).hexdigest())
found = {}
with zipfile.ZipFile(apk) as z:
    require(z.testzip() is None, "Bad ZIP entry")
    for name in z.namelist():
        if re.fullmatch(r"classes\d*\.dex",name): found.update(read_dex(z.read(name)))
for cls,members in wanted.items():
    missing = members-found.get(cls,set())
    require(not missing,str((cls,missing)))
    print("PASS",cls,sorted(members))

def dump(*args):
    return subprocess.check_output(["aapt2","dump",*args,str(apk)]).decode("utf-8","replace")
require("name='com.android.systemui'" in dump("badging").splitlines()[0],"Not SystemUI")
resources = dict(re.findall(r"resource (0x[0-9a-f]+) (\S+)",dump("resources")))
by_name = {v:k for k,v in resources.items()}
xml = dump("xmltree","--file","res/layout/status_bar_mobile_signal_group_inner.xml")
for name in ("group","signal","signal_container","type","type_single","roaming","small_roam",
             "volte_no_service","vowifi","speech_hd","satellite","special_5G","volte"):
    key = "id/mobile_"+name
    require("@" + by_name[key] in xml, "Missing view "+key)
for suffix in [str(n)+tail for n in range(5) for tail in ("","_no_voice")]+["null","satellite_null"]:
    require("drawable/stat_sys_signal_"+suffix in by_name,"Missing signal "+suffix)
require("dimen/status_bar_icon_height" in by_name,"Missing dimension")
print("PASS 13 mobile views, 12 signal resources, status bar dimension")
print("Native stacking detected:",native in found or "layout/status_bar_stacked_mobile_signal_group" in by_name)

#!/usr/bin/env python3
"""Makes the small engine packs in app/engine/<abi>/engine/<abi>.xz from the youtubedl-android library.

The library brings ffmpeg and Python as two zips, about 50 MB. ffmpeg there is linked against dozens of libraries that PlayNKeep
never uses (AV1 and H.265 encoders, subtitles, discs, audio effects...), yet it won't start without them. Each of those is
replaced by an empty stand-in with the same function names. ffmpeg, Python and everything that is used stay untouched.

Run again after changing the version of youtubedl-android:  python3 tools/pack-engine.py   (needs the Android NDK and xz)
"""
import glob, hashlib, io, os, re, shutil, stat, subprocess, sys, tempfile, zipfile
from concurrent.futures import ThreadPoolExecutor

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.environ.get('OUT', os.path.join(HERE, '../app/engine'))
SDK = os.environ.get('ANDROID_HOME', os.path.expanduser('~/Library/Android/sdk'))
BIN = sorted(glob.glob(f'{SDK}/ndk/*/toolchains/llvm/prebuilt/*/bin'))[-1]
GRADLE = os.path.expanduser('~/.gradle/caches/modules-2/files-2.1/io.github.junkfood02.youtubedl-android')
VERSION = re.search(r'youtubedl-android:ffmpeg:([\d.]+)', open(os.path.join(HERE, '../app/build.gradle.kts')).read())[1]
ABIS = {'arm64-v8a': ('aarch64-linux-android26-clang', 'arm64'), 'armeabi-v7a': ('armv7a-linux-androideabi26-clang', 'armthumb'), 'x86_64': ('x86_64-linux-android26-clang', 'x86')}

# What PlayNKeep uses: joining, cutting, MP3, cover pictures, https. (gme, because it is asked about every file.) Everything else ffmpeg asks for becomes a stand-in.
REAL = re.compile(r'lib(av\w+|sw\w+|postproc|gnutls|nettle|hogweed|gmp|idn2|unistring|iconv|z|bz2|lzma|xml2|brotli\w+|mp3lame|x264|dav1d|opus|'
                  r'gme|ogg|vorbis|vorbisenc|webp|webpmux|sharpyuv|png16|android[\w-]*|mediandk|c\+\+_shared|crypto|ssl)\.so')
SKIP_PY = re.compile(r'(\.a$|\.h$|/quickjs/|/test/|/tests/|/idlelib/|/lib2to3/|/ensurepip/|/turtledemo/|/tkinter/|/SelfTest/|/_test\w*\.cpython|/_xxtest|/__pycache__/|/pkgconfig/|/include/|/share/|\.pyi$)')

# With --trace the stand-ins say when they are called, to check that none matters. For testing only.
TRACE = '--trace' in sys.argv

def run(*a): return subprocess.run(a, capture_output=True, text=True, check=True).stdout
def needed(f): return re.findall(r'\(NEEDED\).*\[(.+?)\]', run(f'{BIN}/llvm-readelf', '-d', f))
def soname(f): return (re.findall(r'\(SONAME\).*\[(.+?)\]', run(f'{BIN}/llvm-readelf', '-d', f)) or [os.path.basename(f)])[0]
def symbols(f):
    """name -> (type, size) of what it offers, and the names it wants."""
    has, wants = {}, set()
    for l in run(f'{BIN}/llvm-readelf', '--dyn-syms', '-W', f).splitlines():
        p = l.split()
        if len(p) < 8 or not p[0].endswith(':') or not p[0][:-1].isdigit(): continue
        name = p[7].split('@')[0]
        if p[6] == 'UND': 
            if p[4] == 'GLOBAL': wants.add(name)
        else: has[name] = (p[3], int(p[2], 0))
    return has, wants

def unzip(data, to):
    """Files as path -> path on disk, links as path -> target."""
    files, links = {}, {}
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        for i in z.infolist():
            if i.is_dir(): continue
            if stat.S_ISLNK(i.external_attr >> 16): links[i.filename] = z.read(i).decode(); continue
            files[i.filename] = z.extract(i, to)
    return files, links

def pack(abi):
    clang, filt = ABIS[abi]
    tmp = tempfile.mkdtemp()
    try:
        aar = lambda n: zipfile.ZipFile(glob.glob(f'{GRADLE}/{n}/{VERSION}/*/{n}-{VERSION}.aar')[0])
        lib, ff = aar('library'), aar('ffmpeg')
        bins = []
        for z, n in ((ff, 'libffmpeg.so'), (ff, 'libffprobe.so')): bins.append(z.extract(f'jni/{abi}/{n}', tmp + '/bin'))
        ffiles, flinks = unzip(ff.read(f'jni/{abi}/libffmpeg.zip.so'), tmp + '/ff')
        pfiles, plinks = unzip(lib.read(f'jni/{abi}/libpython.zip.so'), tmp + '/py')
        L = 'usr/lib/'
        def find(name):
            """The file a library name leads to, and the links on the way."""
            for files, links, kind in ((pfiles, plinks, 'py'), (ffiles, flinks, 'ff')):
                via, p = [], L + name
                while p in links: via.append(p); p = os.path.normpath(os.path.join(os.path.dirname(p), links[p]))
                if p in files: return kind, p, files[p], via
        real, fake, queue = {}, {}, [d for b in bins for d in needed(b)]
        seen = set()
        while queue:
            n = queue.pop()
            if n in seen: continue
            seen.add(n); hit = find(n)
            if not hit: continue  # part of Android
            if hit[0] == 'py' or REAL.match(n): real[n] = hit; queue += needed(hit[2])
            else: fake[n] = hit
        wants = set().union(*(symbols(f)[1] for f in bins + [h[2] for h in real.values()]))
        out, links = {}, {}
        for n, (kind, p, f, via) in real.items():
            if kind == 'py': continue
            out['ffmpeg/' + p] = open(f, 'rb').read()
            for v in via: links['ffmpeg/' + v] = flinks[v]
        for n, (_, p, f, _) in fake.items():
            src = 'long write(int, const void *, unsigned long);\n' if TRACE else ''
            for s, (t, size) in sorted(symbols(f)[0].items()):
                if s not in wants: continue
                say = f'write(2, "STAND-IN {s}\\n", {len(s) + 10});' if TRACE else ''
                src += f'__attribute__((aligned(16))) char {s}[{max(size, 8)}];\n' if t == 'OBJECT' else f'void *{s}(void) {{ {say} return 0; }}\n'
            c, o = f'{tmp}/s_{n}.c', f'{tmp}/s_{n}'
            open(c, 'w').write(src or 'int tubenest_empty;\n')
            run(f'{BIN}/{clang}', '-shared', '-fPIC', '-Os', '-fno-builtin', '-w', '-nostdlib', '-Wl,-s', f'-Wl,-soname,{soname(f)}', '-Wl,-z,max-page-size=16384', c, '-o', o, *(['-lc'] if TRACE else []))
            out['ffmpeg/' + L + n] = open(o, 'rb').read()
        for p, f in pfiles.items():
            if not SKIP_PY.search('/' + p): out['python/' + p] = open(f, 'rb').read()
        for p, t in plinks.items():
            if not SKIP_PY.search('/' + p): links['python/' + p] = t
        # Every function ffmpeg wants from these libraries must still be there.
        offered = lambda items: set().union(*(symbols(f)[0].keys() for f in items))
        before = offered([h[2] for h in list(real.values()) + list(fake.values())])
        after = offered([h[2] for h in real.values()] + [f'{tmp}/s_{n}' for n in fake])
        lost = (wants & before) - after
        assert not lost, lost
        # Stored, because xz over everything at once does much better. Alike files next to each other.
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, 'w', zipfile.ZIP_STORED) as z:
            z.writestr(zipfile.ZipInfo('links'), ''.join(f'{p}\t{t}\n' for p, t in sorted(links.items())))
            for p in sorted(out, key=lambda p: ('.so' not in p, os.path.splitext(p)[1], p)): z.writestr(zipfile.ZipInfo(p), out[p])
        raw = buf.getvalue()
        # The first filter knows the processor's code, which saves another megabyte. The xz tool, because Python lacks the one for ARM64.
        data = subprocess.run(['xz', '-c', '--check=crc32', f'--{filt}', '--lzma2=preset=9e,dict=32MiB'], input=raw, capture_output=True, check=True).stdout
        os.makedirs(f'{OUT}/{abi}/engine', exist_ok=True)
        open(f'{OUT}/{abi}/engine/{abi}.xz', 'wb').write(data)
        return f'{abi}: {len(data)/1e6:.1f} MB packed, {len(raw)/1e6:.1f} MB unpacked, {len(fake)} stand-ins for {sum(os.path.getsize(h[2]) for h in fake.values())/1e6:.1f} MB: {" ".join(sorted(fake))}'
    finally: shutil.rmtree(tmp)

if __name__ == '__main__':
    with ThreadPoolExecutor(3) as ex:
        for r in ex.map(pack, sys.argv[2:] if TRACE else ABIS): print(r)

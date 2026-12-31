#!/usr/bin/env python3
"""统一视图：支持 77 仓原始 zip 或单份去重池（owner__repo/<inner>）。"""
import os, zipfile
from pathlib import Path
ROOT = Path('/workspace')
BASE = ROOT / 'public_packs/offline'
POOL = ROOT / 'public_packs/offline_unique_pool.zip'

class PoolView:
    def __init__(self):
        self.zips = sorted(f for f in os.listdir(BASE) if f.endswith('.zip')) if BASE.is_dir() else []
        self.pool = None if self.zips else (zipfile.ZipFile(POOL) if POOL.is_file() else None)
        self.slug_cache = {}
        if self.pool:
            for i in self.pool.infolist():
                if i.is_dir(): continue
                slug, inner = i.filename.split('/', 1)
                self.slug_cache.setdefault(slug.replace('__', '/', 1), []).append((i.filename, inner, i.file_size))
        self._handles = {}

    def repos(self):
        return self.slug_cache.keys() if self.pool else set(f[:-4].replace('__', '/', 1) for f in self.zips)

    def entries(self, repo):
        """yield (read_name, inner_path, size)"""
        if self.pool:
            for rn, inner, size in self.slug_cache.get(repo, ()):
                yield rn, inner, size
        else:
            fn = repo.replace('/', '__') + '.zip'
            zp = BASE / fn
            if not zp.is_file(): return
            z = zipfile.ZipFile(zp)
            for i in z.infolist():
                if i.is_dir(): continue
                yield i.filename, '/'.join(i.filename.split('/')[1:]), i.file_size
            z.close()

    def read(self, repo, read_name):
        if self.pool:
            return self.pool.read(read_name)
        fn = repo.replace('/', '__') + '.zip'
        if fn not in self._handles:
            self._handles[fn] = zipfile.ZipFile(BASE / fn)
        return self._handles[fn].read(read_name)

    def close(self):
        if self.pool: self.pool.close()
        for z in self._handles.values(): z.close()

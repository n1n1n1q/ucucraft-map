import sys, glob, os
from multiprocessing import Pool
import numpy as np
from PIL import Image
from verify_region import check
def job(f):
    n, img, hg = check(f); return f, n, img, hg
if __name__ == "__main__":
    files = sorted(glob.glob(os.path.join(sys.argv[1], "*.mca")))
    res = {}
    with Pool(2) as p:
        for f, n, img, hg in p.imap_unordered(job, files):
            assert n == 1024, (f, n); res[f] = (img, hg)
    xs = [int(os.path.basename(f).split(".")[1]) for f in files]; zs = [int(os.path.basename(f).split(".")[2]) for f in files]
    W = (max(xs) - min(xs) + 1) * 512; H = (max(zs) - min(zs) + 1) * 512
    big = np.zeros((H, W, 3), np.uint8); bh = np.zeros((H, W), np.float32)
    for f, (img, hg) in res.items():
        rx, rz = map(int, os.path.basename(f).split(".")[1:3])
        sl = (slice((rz - min(zs)) * 512, (rz - min(zs) + 1) * 512), slice((rx - min(xs)) * 512, (rx - min(xs) + 1) * 512))
        big[sl] = img; bh[sl] = hg
    gy, gx = np.gradient(bh)
    shade = np.clip(1 + (-gx - gy) * 0.35, 0.45, 1.4)
    Image.fromarray(np.clip(big * shade[..., None], 0, 255).astype(np.uint8)).save(sys.argv[2])
    np.save(sys.argv[2] + '.h.npy', bh)
    print("all ok:", len(files), "regions", big.shape)

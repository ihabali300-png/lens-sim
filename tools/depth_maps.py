# depth map for each scene photo (bright = near, dark = far), made once and shipped with the app
import sys, numpy as np
from PIL import Image, ImageFilter
from transformers import pipeline
pipe = pipeline('depth-estimation', model='depth-anything/Depth-Anything-V2-Base-hf')
for k in ['office', 'car', 'home', 'door']:
    im = Image.open(f'scenes/{k}.jpg').convert('RGB')
    d = np.array(pipe(im)['predicted_depth'].squeeze(), dtype=np.float32)
    lo, hi = np.percentile(d, 1), np.percentile(d, 99.5)
    d = np.clip((d - lo) / (hi - lo + 1e-6), 0, 1)
    out = Image.fromarray((d * 255).astype(np.uint8)).resize((384, 216), Image.LANCZOS).filter(ImageFilter.GaussianBlur(0.6))
    out.save(f'scenes/{k}_depth.png', optimize=True)
    print(k, out.size)

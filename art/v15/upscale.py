# Real-ESRGAN x4plus (BSD-3) por mosaicos de 128 con traslape; salida 4x.
import numpy as np, onnxruntime as ort, sys
from PIL import Image
src, dst = sys.argv[1], sys.argv[2]
s = ort.InferenceSession('art/v15/models/esrgan128.onnx', providers=['CPUExecutionProvider'])
im = np.asarray(Image.open(src).convert('RGB')).astype(np.float32) / 255
H, W = im.shape[:2]; T, O = 128, 16; S = 4
out = np.zeros((H*S, W*S, 3), np.float32); acc = np.zeros((H*S, W*S, 1), np.float32)
ramp = np.ones(T*S, np.float32); r = np.linspace(0, 1, O*S); ramp[:O*S] = r; ramp[-O*S:] = r[::-1]
win = np.minimum.outer(ramp, ramp)[..., None] + 1e-4
ys = list(range(0, H - T, T - 2*O)) + [H - T]; xs = list(range(0, W - T, T - 2*O)) + [W - T]
n = 0
for y in ys:
    for x in xs:
        tile = im[y:y+T, x:x+T].transpose(2, 0, 1)[None]
        o = s.run(None, {'image': tile})[0][0].transpose(1, 2, 0)
        out[y*S:(y+T)*S, x*S:(x+T)*S] += o * win; acc[y*S:(y+T)*S, x*S:(x+T)*S] += win; n += 1
out = np.clip(out / acc, 0, 1)
Image.fromarray((out * 255 + .5).astype(np.uint8)).save(dst); print('tiles', n, out.shape)

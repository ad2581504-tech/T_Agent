| Set | Önce | Sonra | n |
|---|---|---|---|
| groundcua_en | 53.3 | 71.1 | 381 |
| groundcua_tr | 21.8 | 47.0 | 381 |
| ssv2 | 76.9 | 71.4 | 1272 |
| tr_synth | 57.1 | 94.5 | 385 |
| tr_synth_zoom2 | 60.8 | 87.0 | 385 |

ONNX (CPU):
```
{
 "sizes_mb": {
  "decoder.onnx": 520.2,
  "decoder_int8.onnx": 245.7,
  "text_encoder.onnx": 315.6,
  "text_encoder_int8.onnx": 194.2,
  "vision_encoder.onnx": 349.5,
  "vision_encoder_int8.onnx": 108.2
 },
 "torch": {
  "acc": 95.0,
  "ms_median": 3303.3
 },
 "onnx_fp32": {
  "acc": 95.0,
  "ms_median": 3045.4
 },
 "onnx_int8": {
  "acc": 93.3,
  "ms_median": 2349.2
 }
}
```
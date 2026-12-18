| Set | Önce | Sonra | n |
|---|---|---|---|
| groundcua_en | 51.4 | 65.5 | 403 |
| groundcua_tr | 24.2 | 40.2 | 400 |
| ssv2 | 76.9 | 74.0 | 1272 |
| tr_synth | 57.4 | 93.5 | 385 |
| tr_synth_zoom2 | 60.3 | 86.5 | 385 |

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
  "acc": 88.3,
  "ms_median": 3480.0
 },
 "onnx_fp32": {
  "acc": 90.0,
  "ms_median": 3334.2
 },
 "onnx_int8": {
  "acc": 91.7,
  "ms_median": 2488.2
 }
}
```
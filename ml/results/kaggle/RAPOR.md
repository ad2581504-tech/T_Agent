| Set | Önce | Sonra | n |
|---|---|---|---|
| groundcua_en | 53.7 | 70.7 | 423 |
| groundcua_tr | 23.0 | 47.5 | 400 |
| ssv2 | 76.9 | 71.1 | 1272 |
| tr_synth | 57.7 | 95.3 | 385 |
| tr_synth_zoom2 | 60.8 | 88.8 | 385 |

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
  "acc": 91.7,
  "ms_median": 3796.9
 },
 "onnx_fp32": {
  "acc": 96.7,
  "ms_median": 3611.0
 },
 "onnx_int8": {
  "acc": 95.0,
  "ms_median": 2775.6
 }
}
```
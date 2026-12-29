# T-Agent yerel konumlandırma modeli (GoClick-Base ince ayarı)

Bulut planlayıcı (EVREN) "Kaydet düğmesine tıkla" der; bu küçük yerel model ekran
görüntüsünde o öğenin **x,y** noktasını verir. Taban model: [GoClick-Base](https://huggingface.co/HongxinLi/GoClick-Base)
(MIT, Florence-2 tabanlı, ~0,27 milyar parametre). Uygulamalarda 0.10.0 sürümünden beri isteğe bağlıdır,
varsayılan olarak kapalıdır.

## Klasörler

| Yol | Ne |
|---|---|
| `goclick/model.py` | Yükleme, istem kalıpları, nokta ayrıştırma, iki geçişli yakınlaştırma |
| `eval/evaluate.py` | Doğruluk ölçümü (nokta hedef kutusunda mı): ScreenSpot-v2, jsonl setler |
| `data/synth/generate.py` | Türkçe sentetik Windows 11 / Android ekranları (Playwright, kesin kutular) |
| `data/groundcua.py` | GroundCUA (MIT, gerçek masaüstü) alt kümesi + Türkçe çeviri |
| `train/train.py` | İnce ayar (accelerate, fp16, tek/çift GPU) |
| `export/export_onnx.py` | ONNX + INT8 dışa aktarma, CPU hızı ve uyum ölçümü |
| `kaggle/goclick_tr_finetune.ipynb` | Kaggle'da tek tıkla tüm hat |
| `results/` | Ölçüm sonuçları (Actions buraya yazar) |

## Kaggle'da eğitim

1. kaggle.com → *Create → Notebook* → *File → Import Notebook* → GitHub bağlantısı:
   `ml/kaggle/goclick_tr_finetune.ipynb` (dal: `claude/project-thread-0wegmw`).
2. Settings: *GPU T4 x2*, *Internet On*.
3. *Save Version → Save & Run All*. Bitince *Output* içinde `goclick_tr.zip` ve `results/RAPOR.md`.

## İstem kalıbı

Türkçe tarif için: `Hedefi bul: {tarif} (Output the center coordinates of the target)`.
Çıktı `(<loc_x>,<loc_y>)`, x ve y 0-999 arası (görüntü genişliği/yüksekliğine göre).

## Lisanslar

Kod Apache-2.0 (depo lisansı). Taban model MIT. GroundCUA MIT. Simgeler: Fluent UI System Icons (MIT),
Material Symbols (Apache-2.0). Yazı tipleri: Roboto, Inter, Noto Sans, Open Sans, Source Sans 3 (SIL OFL).

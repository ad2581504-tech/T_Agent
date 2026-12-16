"""GoClick'i ONNX'e (ve INT8'e) çevirir, CPU hızını ve PyTorch ile uyumunu ölçer.

Üç parça: görüntü kodlayıcı, metin kodlayıcı (görüntü + istem), kod çözücü
(önbelleksiz; çıktı ~8 belirteç olduğu için yeterince hızlı).

  python ml/export/export_onnx.py --model HongxinLi/GoClick-Base --out onnx_out
"""
from __future__ import annotations

import argparse
import json
import os
import sys
import time

import numpy as np
import torch

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))
from ml.goclick.model import Grounder, build_prompt, parse_point  # noqa: E402


class VisionEnc(torch.nn.Module):
    def __init__(self, m):
        super().__init__()
        self.m = m

    def forward(self, pixel_values):
        return self.m._encode_image(pixel_values)


class TextEnc(torch.nn.Module):
    def __init__(self, m):
        super().__init__()
        self.m = m

    def forward(self, image_features, input_ids):
        emb = self.m.get_input_embeddings()(input_ids)
        emb = torch.cat([image_features, emb], dim=1)
        mask = torch.ones(emb.shape[:2], dtype=torch.long, device=emb.device)
        return self.m.language_model.get_encoder()(inputs_embeds=emb, attention_mask=mask).last_hidden_state


class Dec(torch.nn.Module):
    def __init__(self, m):
        super().__init__()
        self.m = m

    def forward(self, decoder_input_ids, encoder_hidden_states):
        lm = self.m.language_model
        h = lm.get_decoder()(input_ids=decoder_input_ids, encoder_hidden_states=encoder_hidden_states).last_hidden_state
        return lm.lm_head(h[:, -1:, :]) + lm.final_logits_bias[:, None, :] if hasattr(lm, "final_logits_bias") else lm.lm_head(h[:, -1:, :])


class OnnxGrounder:
    def __init__(self, d: str, suffix: str = ""):
        import onnxruntime as ort
        o = ort.SessionOptions()
        o.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_ALL
        mk = lambda n: ort.InferenceSession(os.path.join(d, f"{n}{suffix}.onnx"), o, providers=["CPUExecutionProvider"])
        self.v, self.e, self.dec = mk("vision_encoder"), mk("text_encoder"), mk("decoder")
        self.meta = json.load(open(os.path.join(d, "meta.json")))

    def run(self, pixel_values: np.ndarray, input_ids: np.ndarray) -> list[int]:
        f = self.v.run(None, {"pixel_values": pixel_values})[0]
        h = self.e.run(None, {"image_features": f, "input_ids": input_ids})[0]
        ids = list(self.meta["start_ids"])
        for _ in range(16):
            logits = self.dec.run(None, {"decoder_input_ids": np.array([ids], dtype=np.int64), "encoder_hidden_states": h})[0]
            nxt = int(logits[0, -1].argmax())
            ids.append(nxt)
            if nxt == self.meta["eos"]:
                break
        return ids


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", default="HongxinLi/GoClick-Base")
    ap.add_argument("--out", required=True)
    ap.add_argument("--check", default="", help="uyum için jsonl ya da 'screenspot_v2'")
    ap.add_argument("--n", type=int, default=60)
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)

    g = Grounder.load(a.model, device="cpu", dtype=torch.float32)
    m = g.model
    gc = m.generation_config
    start = [gc.decoder_start_token_id if gc.decoder_start_token_id is not None else m.config.text_config.decoder_start_token_id]
    if getattr(gc, "forced_bos_token_id", None) is not None:
        start.append(gc.forced_bos_token_id)
    meta = {"start_ids": start, "eos": gc.eos_token_id if isinstance(gc.eos_token_id, int) else gc.eos_token_id[0],
            "image_size": list(g.processor.image_processor.size.values()) if isinstance(g.processor.image_processor.size, dict) else g.processor.image_processor.size,
            "image_mean": g.processor.image_processor.image_mean, "image_std": g.processor.image_processor.image_std}
    json.dump(meta, open(os.path.join(a.out, "meta.json"), "w"), indent=1)
    print("meta", meta)

    from PIL import Image
    img = Image.new("RGB", (1280, 720), "white")
    enc = g.processor(text=[build_prompt("close button")], images=[img], return_tensors="pt")
    pv, ids = enc["pixel_values"], enc["input_ids"]
    with torch.no_grad():
        feats = VisionEnc(m)(pv)
        hid = TextEnc(m)(feats, ids)
    kw = dict(opset_version=17, do_constant_folding=True)
    if tuple(int(x) for x in torch.__version__.split(".")[:2]) >= (2, 5):
        kw["dynamo"] = False  # yeni sürümlerde varsayılan dynamo dışa aktarıcı Florence'ın uzak kodunda sorun çıkarıyor
    torch.onnx.export(VisionEnc(m), (pv,), os.path.join(a.out, "vision_encoder.onnx"), input_names=["pixel_values"],
                      output_names=["image_features"], dynamic_axes={"pixel_values": {0: "b"}, "image_features": {0: "b"}}, **kw)
    torch.onnx.export(TextEnc(m), (feats, ids), os.path.join(a.out, "text_encoder.onnx"), input_names=["image_features", "input_ids"],
                      output_names=["encoder_hidden_states"], dynamic_axes={"image_features": {0: "b"}, "input_ids": {0: "b", 1: "t"},
                                                                             "encoder_hidden_states": {0: "b", 1: "s"}}, **kw)
    dids = torch.tensor([start + [1]], dtype=torch.long)
    torch.onnx.export(Dec(m), (dids, hid), os.path.join(a.out, "decoder.onnx"), input_names=["decoder_input_ids", "encoder_hidden_states"],
                      output_names=["logits"], dynamic_axes={"decoder_input_ids": {0: "b", 1: "t"}, "encoder_hidden_states": {0: "b", 1: "s"}}, **kw)

    from onnxruntime.quantization import QuantType, quantize_dynamic
    for n in ("vision_encoder", "text_encoder", "decoder"):
        # Conv katmanları (ConvInteger) CPU'da desteklenmiyor; yalnız MatMul/Gemm nicemlenir.
        quantize_dynamic(os.path.join(a.out, f"{n}.onnx"), os.path.join(a.out, f"{n}_int8.onnx"),
                         weight_type=QuantType.QInt8, op_types_to_quantize=["MatMul", "Gemm"])
    sizes = {f: round(os.path.getsize(os.path.join(a.out, f)) / 2**20, 1) for f in sorted(os.listdir(a.out)) if f.endswith(".onnx")}
    print("boyutlar (MB)", sizes)

    # Uyum ve hız: PyTorch vs ONNX fp32 vs INT8
    from ml.eval.evaluate import load_set
    items = list(load_set(a.check, a.n)) if a.check else [(img, "close button", [0, 0, 1, 1], "dummy")]
    res = {"sizes_mb": sizes}
    torch.set_num_threads(os.cpu_count())
    for tag, suffix in (("torch", None), ("onnx_fp32", ""), ("onnx_int8", "_int8")):
        og = OnnxGrounder(a.out, suffix) if suffix is not None else None
        hits, times = 0, []
        for im, q, box, _ in items:
            e = g.processor(text=[build_prompt(q)], images=[im], return_tensors="pt")
            t = time.perf_counter()
            if og is None:
                with torch.no_grad():
                    out = m.generate(input_ids=e["input_ids"], pixel_values=e["pixel_values"], max_new_tokens=16, do_sample=False, num_beams=1)[0].tolist()
            else:
                out = og.run(e["pixel_values"].numpy(), e["input_ids"].numpy())
            times.append(time.perf_counter() - t)
            p = parse_point(g.processor.tokenizer.decode(out, skip_special_tokens=False))
            hits += p is not None and box[0] <= p[0] * im.width <= box[2] and box[1] <= p[1] * im.height <= box[3]
        res[tag] = {"acc": round(100 * hits / len(items), 1), "ms_median": round(1000 * float(np.median(times[1:] or times)), 1)}
        print(tag, res[tag], flush=True)
    json.dump(res, open(os.path.join(a.out, "bench.json"), "w"), indent=1)


if __name__ == "__main__":
    main()

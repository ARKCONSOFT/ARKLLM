# Item 5 — Publisher-sourced model replacements (approved)
Replaced the two uncensored third-party variants after explicit user approval,
leaving Gemma 4 E2B unchanged. The official LiquidAI LFM2.5-1.2B-Instruct GGUF
uses lfm2 architecture; the ggml-org SmolLM3-3B GGUF is a conversion of
HuggingFaceTB's original instruction-tuned checkpoint, using smollm3.
Both architecture names and loader cases are supported by pinned llama.cpp
b13716 (src/llama-arch.cpp and src/llama-model.cpp). Its ChatML formatter
supports the chat format shared by the two models. SmolLM3 is run in its
documented no-think format, preserving personal system instructions.

| Model | Pinned revision | Exact bytes | SHA-256 | License |
| --- | --- | ---: | --- | --- |
| LFM2.5-1.2B-Instruct-Q4_K_M.gguf | 4e7112f1437070cf9f49aeb93ad965b946029f75 | 730895168 | b1b3de114215d9507409a662a501a631095a479a419584e8a2ded6304b19b4f5 | LFM Open License v1.0 |
| SmolLM3-Q4_K_M.gguf | 4965cb60b150737b68a0408c36aeefb65078f894 | 1915305312 | 8334b850b7bd46238c16b0c550df2138f0889bf433809008cc17a8b05761863e | Apache 2.0 |

Publisher file pointer metadata and pinned model page SHA-256 were checked:
- https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/blob/4e7112f1437070cf9f49aeb93ad965b946029f75/LFM2.5-1.2B-Instruct-Q4_K_M.gguf
- https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/raw/main/LFM2.5-1.2B-Instruct-Q4_K_M.gguf
- https://huggingface.co/ggml-org/SmolLM3-3B-GGUF/raw/4965cb60b150737b68a0408c36aeefb65078f894/SmolLM3-Q4_K_M.gguf
- https://huggingface.co/HuggingFaceTB/SmolLM3-3B/blob/main/chat_template.jinja
- https://www.liquid.ai/lfm-license (commercial rights subject to annual-revenue threshold; see full terms).
- https://huggingface.co/HuggingFaceTB/SmolLM3-3B (Apache 2.0, keep license and required notices if redistributing).

Actual model bytes must still be verified by the existing Transfer verifier
during device download. No claim is made that runtime model loading, speed,
or Malayalam quality has been device-tested. Old model keys are retired;
new filenames prevent old files or verification stamps being reused. Existing
files are left on device, old selections fall back to Gemma, and downloads
are opt-in. Test both downloads on Wi-Fi, network interruption/Retry and
app closure/relaunch; verify SHA-256 on download, load, short query, identity
and customer drafting, cancellation, context fallback and clear low-RAM errors.

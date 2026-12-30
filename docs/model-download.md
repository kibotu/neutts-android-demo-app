# 📓 NeuTTS model weights — download and place

> This guide is plain markdown that reads like a Jupyter notebook.
> Run the `In [n]` cells top to bottom; `Out [n]` shows what you should see.
> Nothing here is optional except the last cell.
>
> Prefer the app to do it? On first launch it downloads exactly these files
> itself (the "Model files" card). This guide is the manual route: offline
> setup, or checking copies against the repo's `SHA256SUMS`.

---

The app speaks with three GGUF weights plus a Japanese dictionary. They are
**not** in the git repo: they sit behind a gated Hugging Face license, so
every build machine fetches them once. This is also what the release workflow
does, using the `HF_TOKEN` repo secret.

After the download, the tree must look like this:

```
app/src/main/assets/models/
├── neutts-backbone-q8_0.gguf        51.6 MB
├── neutts-decoder-q8_0.gguf         23.3 MB
├── neutts-voice-encoder-q8_0.gguf   46.9 MB
└── japanese/
    ├── char.bin, COPYING, left-id.def, matrix.bin, pos-id.def,
    │   rewrite.def, right-id.def, sys.dic, unk.dic   (sys.dic is 98.3 MB)
```

That is ~224 MB. Put it exactly in `app/src/main/assets/models/` — the app
copies it from assets into internal storage on first launch, and the engine
opens the files by path from there.

---

## 1. Account and token

1. Sign in at huggingface.co.
2. Open [neuphonic/neutts-mini-1](https://huggingface.co/neuphonic/neutts-mini-1)
   and accept the gated terms — downloads fail with 401 until you do.
3. Need a token? Create one at [huggingface.co/settings/tokens](https://huggingface.co/settings/tokens).

**In [1]:**

```bash
hf auth login        # browser login, or paste a token from the settings page
```

**Out [1]:**

```
Tip: you can also use a token from huggingface.co/settings/tokens
```

**In [2]:**

```bash
hf auth whoami
```

**Out [2]:**

```
@your-handle
```

No `hf` command? `pip install -U huggingface_hub` ships it (v1+), or use the
installer linked from the Hub docs. Prefer an env var? Set `HF_TOKEN` and skip
`hf auth login`.

---

## 2. Download

Run from the repository root so the files land in the right folder.

**In [3]:**

```bash
hf download neuphonic/neutts-mini-1 --include "*.gguf" --local-dir app/src/main/assets/models
```

**Out [3]:**

```
Fetching 3 files: 100%  ━━━━━━━━━━━  121.8 MB in 42s
app/src/main/assets/models/neutts-backbone-q8_0.gguf
app/src/main/assets/models/neutts-decoder-q8_0.gguf
app/src/main/assets/models/neutts-voice-encoder-q8_0.gguf
```

**In [4]:**

```bash
hf download neuphonic/neutts-mini-1 --include "japanese/*" --local-dir app/src/main/assets/models
```

**Out [4]:**

```
Fetching 9 files: 100%  ━━━━━━━━━━━  102.4 MB in 38s
app/src/main/assets/models/japanese/sys.dic
...
```

---

## 3. Check the tree

**In [5]:**

```powershell
Get-ChildItem app\src\main\assets\models -Recurse -File |
    Select-Object @{n = "MB"; e = { [Math]::Round($_.Length / 1MB, 1) } }, FullName
```

**Out [5]:**

```
MB  FullName
51.6  E:\...\app\src\main\assets\models\neutts-backbone-q8_0.gguf
23.3  E:\...\app\src\main\assets\models\neutts-decoder-q8_0.gguf
46.9  E:\...\app\src\main\assets\models\neutts-voice-encoder-q8_0.gguf
...
```

Three `.gguf` at the top level, nine files under `japanese/`, ~224 MB total.
The repo also publishes `SHA256SUMS` if you want to verify your copies.

---

## 4. No hf CLI? Plain curl

Same result, any machine with `curl` and a token in `$env:HF_TOKEN`
(or `$HF_TOKEN` on Linux/macOS). This is exactly what the CI workflow runs.

**In [6]:**

```powershell
$base = "https://huggingface.co/neuphonic/neutts-mini-1/resolve/main"
$dst  = "app\src\main\assets\models"
New-Item -ItemType Directory -Force "$dst\japanese" | Out-Null
foreach ($f in @("neutts-backbone-q8_0.gguf", "neutts-decoder-q8_0.gguf",
                 "neutts-voice-encoder-q8_0.gguf")) {
    curl.exe -fsSL -H "Authorization: Bearer $env:HF_TOKEN" -o "$dst\$f" "$base/$f"
}
foreach ($f in @("char.bin", "COPYING", "left-id.def", "matrix.bin", "pos-id.def",
                 "rewrite.def", "right-id.def", "sys.dic", "unk.dic")) {
    curl.exe -fsSL -H "Authorization: Bearer $env:HF_TOKEN" -o "$dst\japanese\$f" "$base/japanese/$f"
}
```

**Out [6]:**

```
(silence means success — curl -f fails loudly on a 401 or 404)
```

---

## 5. Gotcha: the app copies once

On first launch the app copies assets into internal storage and leaves a
marker so it never copies again. If you replace the weights **after** a
launch, the old copy stays. Clear the marker (or the app's data) and relaunch:

**In [7]:**

```bash
adb shell run-as com.example.neuttsdemo rm files/.models.done
```

**Out [7]:**

```
(no output)
```

---

Done — weights in place. Build and run:

```bash
./gradlew :app:assembleDebug
```

See the [README](../README.md) for requirements and the rest. The weights
stay under the NeuTTS Open License and the gated repo's terms: fine for
personal and demo use, check the license before redistributing.
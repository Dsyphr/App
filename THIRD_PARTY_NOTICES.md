# Third-party notices

Dsyphr is built on open-source work. The notices below are also packaged in the
Android app and published at <https://dsyphr.github.io/licenses/>.

## AI4Bharat IndicTrans2

The on-device translation models are derived from **IndicTrans2** by AI4Bharat
(`ai4bharat/indictrans2-indic-en-dist-200M` and
`ai4bharat/indictrans2-en-indic-dist-200M`), exported to INT8 ONNX by the Dsyphr
pipeline. IndicTrans2 is distributed under the MIT License.

- Project: <https://github.com/AI4Bharat/IndicTrans2>
- Paper: *IndicTrans2: Towards High-Quality and Accessible Machine Translation
  Models for all 22 Scheduled Indian Languages*, TMLR 2023.
- Model bundle: <https://huggingface.co/animeshpthk/dsyphr-indictrans2-mobile>

```text
MIT License

Copyright (c) AI4Bharat.

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## AI4Bharat IndicXlit

Romanized Indic input is converted to native script with **IndicXlit v1.0** by
AI4Bharat, exported to INT8 ONNX by
[`wasi-master/indicxlit-onnx`](https://huggingface.co/wasi-master/indicxlit-onnx).
IndicXlit is distributed under the MIT License.

- Project: <https://github.com/AI4Bharat/IndicXlit>
- Paper: *Aksharantar: Open Indic-language Transliteration datasets and
  models for the Next Billion Users*, Madhani et al., 2022.
- Bundle: <https://huggingface.co/wasi-master/indicxlit-onnx>

```text
MIT License

Copyright (c) AI4Bharat.

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## wordfreq word lists

The English word lists used by the romanized-input gate are derived from
[`wordfreq`](https://github.com/rspeer/wordfreq) 3.1.1 (Robyn Speer). The
wordfreq code is Apache-2.0; the frequency data, and the derived top-word
lists shipped here, are licensed under
[CC-BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).

## ONNX Runtime

The app runs the exported models with ONNX Runtime.

```text
MIT License

Copyright (c) Microsoft Corporation. All rights reserved.

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Android and Kotlin libraries

Jetpack Compose, AndroidX, Kotlin, Kotlin Coroutines and the other Android
libraries are licensed under the Apache License 2.0. Their license files are
included in the APK under `META-INF/`.

## Supabase and Firebase

Supabase Kotlin and Firebase Cloud Messaging are used under their respective
open-source licenses. Their license files are included in the APK under
`META-INF/`.

## Dsyphr

The Dsyphr app and translation modules are licensed under GPL-3.0-only. See the
repository [LICENSE](LICENSE).

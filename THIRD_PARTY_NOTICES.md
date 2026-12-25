# Third-party notices

## Tabler Icons

The input-method toolbar uses adapted Android vector versions of the following
icons from [Tabler Icons](https://github.com/tabler/tabler-icons): `terminal-2`,
`command`, `backspace`, `corner-down-left`, `space`, and `keyboard`. The source
revision is `5a0fe38e97784d94279ce4eb1bf85f9a91bf027e`.

MIT License

Copyright (c) 2020-2026 Paweł Kuna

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

## Android Open Source Project Pinyin dictionary

`app/src/main/res/raw/pinyin_dictionary.tsv` and
`app/src/main/assets/rime/inktalk_pinyin.dict.yaml` are modified UTF-8 extracts
of `jni/data/rawdict_utf16_65105_freq.txt` from the
[Android Open Source Project PinyinIME repository](https://android.googlesource.com/platform/packages/inputmethods/PinyinIME/).
The TSV fallback groups entries by untoned pinyin and retains at most 12
high-frequency candidates for each key. The Rime dictionary retains all 65,105
source rows, spaced syllables, and rounded source weights. Source revision:
`49aebad1c1cfbbcaa9288ffed5161e79e57c3679`.

Copyright (c) 2009, The Android Open Source Project

Licensed under the Apache License, Version 2.0 (the "License"); you may not use
this file except in compliance with the License. You may obtain a copy of the
License at <https://www.apache.org/licenses/LICENSE-2.0>.
The source NOTICE and complete license text are included in
[`licenses/AOSP-PINYINIME-NOTICE.txt`](licenses/AOSP-PINYINIME-NOTICE.txt).

Unless required by applicable law or agreed to in writing, software distributed
under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR
CONDITIONS OF ANY KIND, either express or implied. See the License for the
specific language governing permissions and limitations under the License.

## Experimental librime engine

InkTalk's optional offline intelligent-pinyin engine builds
[librime](https://github.com/rime/librime) from source at commit
`33e78140250125871856cdc5b42ddc6a5fcd3cd4` (librime 1.17.0). The build enables
only the core, dictionary, gears, and levers modules. Lua, Predict, Octagram,
and externally loaded plugins are disabled.

The source preparation script pins and validates the following components:

| Component | Version or revision | Selected license |
|---|---|---|
| [librime](https://github.com/rime/librime) | `33e78140250125871856cdc5b42ddc6a5fcd3cd4` | BSD-3-Clause |
| [Boost](https://github.com/boostorg/boost) | `1.89.0`, archive SHA-256 `67acec02d0d118b5de9eb441f5fb707b3a1cdd884be00ca24b9a73c995511f74` | BSL-1.0 |
| [yaml-cpp](https://github.com/jbeder/yaml-cpp) | `2f86d13775d119edbb69af52e5f566fd65c6953b` | MIT |
| [LevelDB](https://github.com/google/leveldb) | `99b3c03b3284f5886f9ef9a4ef703d57373e61be` | BSD-3-Clause |
| [marisa-trie](https://github.com/s-yata/marisa-trie) | `3e87d53b78e15f2f43783d5e376561a8c9722051` | BSD-2-Clause option |
| [OpenCC](https://github.com/BYVoid/OpenCC) | `556ed22496d650bd0b13b6c163be9814637970ae` | Apache-2.0 |
| RapidJSON, vendored by OpenCC | OpenCC-pinned source | MIT |
| darts-clone, vendored by librime | librime-pinned source | BSD-3-Clause |
| utf8cpp, vendored by librime | librime-pinned source | BSL-1.0 |

The Android library is linked with the Android NDK's static libc++ runtime.
The applicable Android NDK and LLVM notices remain available in the installed
NDK `NOTICE` and source license files. Upstream license texts are also retained
inside the source trees fetched by `scripts/prepare_librime_sources.sh`.

Trime, Fcitx5, Rime-Ice, Rime-Frost, librime-lua, librime-predict, and
librime-octagram code or data are not included in this build. Complete license
texts are packaged in the APK at
`assets/third_party_licenses/THIRD_PARTY_LICENSES.txt`.

# 第三方参考与许可

> 本项目原创部分采用 [MITNC-1.0](../LICENSE)（MIT + NO CLAUDE License）。下列第三方组件、参考项目与图标资源仍遵循各自原有许可证；MITNC-1.0 不改变第三方原有许可。

## FunClass

课岛 1.2.0 的提醒可靠性实现参考了开源项目 **FunClass** 的 v2.1 版本：

- 项目：<https://github.com/my-fun-bit/FunClass>
- 版本：<https://github.com/my-fun-bit/FunClass/releases/tag/v2.1>
- 许可：MIT License

参考范围包括：高优先级系统闹钟通道（`AlarmManager.setAlarmClock`）与回退、广播接收器内的短时唤醒锁、后台定时兜底重排、国产 ROM 电池优化/自启动入口、可选的静默前台守护服务，以及通知的“关闭提醒”动作。课岛中的实现为适配本项目的本地存储、Live Updates 和课程提醒结构做了重写；原始 FunClass 项目及其资源没有包含在本仓库的 APK 或源码包中。FunClass 与课岛没有隶属或背书关系。

FunClass 的 MIT 许可文本如下：

```text
MIT License

Copyright (c) 2026 MyFun (my-fun-bit)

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

## 其他组件

- Jetpack Compose、Material 3、Navigation、Lifecycle、Coroutines：Apache License 2.0。
- AndroidX Core 1.17.0：Apache License 2.0。
- Google ML Kit Text Recognition v2（Chinese）：Google APIs 条款；模型随 APK 打包。
- Material Symbols 图标：Apache License 2.0；详见 `app/src/main/assets/LICENSE_MaterialSymbols.txt`。

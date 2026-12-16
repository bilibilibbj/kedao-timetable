# AI 识别（可选）

课岛的图片识别默认使用内置的端侧中文 OCR，不需要联网、不需要 API Key。1.3.0 起，图片识别增加可选的 **AI 识别**：适合 OCR 漏字、表格线干扰、或学校课表字段顺序不固定时的补充方案。

AI 识别不是必选项。没有配置 AI 时，所有图片识别功能照常使用本地 OCR。

## 识别方式

![图片识别时选择本地 OCR 或 AI 识别](screenshots/18-ai-recognition-method.png)

进入「导入课表 → 上传课表图片」后，在页面顶部选择：

- **本地 OCR**：默认。图片不上传，使用手机上的 ML Kit 中文 OCR，再按星期/节次位置还原课程。
- **AI 识别**：把图片发送到你在设置中填写的服务商，由视觉模型直接返回结构化课程列表。

切换识别方式不会影响已经选择的图片；识别结果仍会进入「核对课程」页，逐门检查后再导入。

## 在设置中配置

![设置 → AI 识别](screenshots/17-ai-settings.png)

进入「设置」页，找到 **AI 识别**：

| 字段 | 说明 | 示例 |
| --- | --- | --- |
| 服务商地址（Base URL） | OpenAI 兼容的接口地址；通常写到版本路径，例如 `/v1` | `https://api.openai.com/v1` |
| 模型 | 必须支持图片输入（视觉）的模型 | `gpt-4o-mini`、`qwen-vl-max` |
| API Key | 服务商控制台创建的密钥。仅保存在本机应用私有存储 | `sk-...` |

点击 API Key 右侧的「显示/隐藏」可以切换明文。配置会随输入即时保存。

### 服务商地址怎么填

应用会请求 `POST {Base URL}/chat/completions`。地址处理规则：

- 填写 `https://api.openai.com/v1` → 请求 `https://api.openai.com/v1/chat/completions`。
- 只填写域名（如 `https://api.openai.com`）→ 自动补成 `/v1/chat/completions`。
- 填写带版本路径的其他服务商地址（如 `https://ark.cn-beijing.volces.com/api/v3`）→ 补成 `.../api/v3/chat/completions`。
- 直接填写完整 `.../chat/completions` → 原样使用。
- 没有写 `http://` 或 `https://` 时按 HTTPS 处理。

接口需要兼容 OpenAI 的 `chat/completions` 请求与 `choices[0].message.content` 响应格式。是否支持图片，取决于模型本身；纯文本模型会返回错误。

## 请求与结果

应用会把图片缩放到最长边 2048 像素并转为 JPEG，再以 base64 `image_url` 发送，同时附带一段中文字段说明，要求模型返回：

```json
{
  "courses": [
    {
      "name": "示例课程",
      "teacher": "示例教师",
      "location": "示例校区 [桂]二教402【公共教室】",
      "dayOfWeek": 5,
      "startPeriod": 3,
      "endPeriod": 4,
      "weeks": [3, 7, 8, 9, 10, 12, 13, 14, 15, 16, 17, 18]
    }
  ]
}
```

解析器会做容错：

- `dayOfWeek` 接受数字、`周一`/`星期一`、英文星期；
- `startPeriod`/`endPeriod` 接受整数，也接受 `period: "3-4节"`；
- `weeks` 接受整数数组、`"3-5周,7-10周"` 字符串或字符串数组；
- 缺少 `weeks` 时按当前总周数补齐并给出核对提示；
- 缺少名称、星期或节次的条目会被跳过，并在核对页提示跳过数量；
- 同一课程的多条结果会按课程名/教师/地点/星期/节次合并周次。

模型可能返回 Markdown 代码块、前后解释文字或 `content` 为分段数组；这些情况都会先做兼容处理，再解析 JSON。

## 隐私与安全

- 只有选择「AI 识别」并开始识别时，图片才会发送到你填写的服务商；本地 OCR 不会上传图片。
- 请求只发送到配置的 Base URL；API Key 通过 `Authorization: Bearer ...` 发送给该服务商。
- 服务商地址、模型和 API Key 保存在本机应用的私有 SharedPreferences 中；课岛没有云端账号，不会把配置同步到其他服务器。
- 当前没有对 API Key 做单独的加密存储。请在个人设备上使用，不要把含密钥的截图或备份发给他人。
- AI 识别会消耗服务商的额度；课岛不代管也不转售 API Key。

## 错误提示

核对页或图片识别页会显示以下常见错误：

- `请先在 设置 → AI 识别 中填写...`：配置不完整。
- `API Key 无效或没有权限（HTTP 401）`：检查密钥、权限或是否复制了多余字符。
- `接口地址不存在（HTTP 404）`：检查 Base URL 是否包含正确的版本路径。
- `服务商拒绝访问...（HTTP 403）`：检查模型是否开通、账号是否有视觉模型权限。
- `请求过于频繁或额度不足（HTTP 429）`：稍后再试或检查余额。
- `请求超时`、`无法连接服务商`：检查网络和 Base URL。
- `AI 返回内容不是有效 JSON` / `没有 courses 课程数组`：换用更稳定的视觉模型，或切回本地 OCR。

## 验证范围

- 单元测试：端点拼接、OpenAI 兼容请求体、字符串/数组 content 提取、代码块 JSON、星期/节次/周次规范化、缺周次回退、跳过坏条目、合并。
- Android 16.1 模拟器：使用本地 mock 的 OpenAI 兼容服务，验证了配置保存、识别方式切换、真实 HTTP 请求（`POST /v1/chat/completions`、Bearer Key、base64 图片）、3 门课程核对页展示与字段还原。
- 未使用真实第三方 API Key 做在线模型效果评测；不同视觉模型对课表的准确率会有差异，识别结果应以核对页为准。

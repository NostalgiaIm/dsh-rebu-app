<div align="center">

# DeepSeek REbu

**基于 Kotlin 与 Jetpack Compose 的 DeepSeek 原生 Android 客户端**

使用 DeepSeek Anthropic 兼容 API，提供图片与文件上传、流式回复、消息编辑、
本地会话持久化和原图全屏预览。

[简体中文](README.md) · [English](README_EN.md)

![Kotlin](https://img.shields.io/badge/Kotlin-2.2.20-7F52FF?logo=kotlin&logoColor=white)
![Android](https://img.shields.io/badge/Android-API%2024%2B-3DDC84?logo=android&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Room](https://img.shields.io/badge/Database-Room-6DB33F?logo=sqlite&logoColor=white)
![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)

</div>

> 当前项目是 Kotlin 原生重写版本，处于早期开发阶段。核心聊天、附件选择、
> 图片预览和本地消息存储已经接入，更多设置与生产级错误处理仍在完善。
>
> 本项目由社区个人独立开发，与深度求索及 DeepSeek 官方没有关联，仅供个人学习和自用。
> 使用时请遵循[DeepSeek 开放平台服务协议](https://cdn.deepseek.com/policies/zh-CN/deepseek-open-platform-terms-of-service.html)。

## 项目简介

DeepSeek REbu 是一个面向 Android 的原生聊天客户端示例项目。项目保留了原项目
Issue #1 关注的附件流程，并将附件复制到应用私有目录，避免系统选择器 Uri 失效。

## 已实现功能

- DeepSeek Anthropic 兼容 Messages API
- Files API 图片与文档上传
- SSE 流式文本回复
- Photo Picker 多选图片
- 系统相机导入图片
- 消息中的图片点击全屏查看原图
- 输入框附件删除
- 长按用户消息进入编辑状态
- Room 本地保存消息与附件关系
- EncryptedSharedPreferences 加密保存 API Key
- 底部附件面板的 `+ / ×` 展开动画

## 技术栈

| 分类 | 技术 |
| --- | --- |
| 语言 | Kotlin 2.2.20 |
| UI | Jetpack Compose Material 3 |
| 状态 | ViewModel、StateFlow、Coroutines |
| 数据库 | Room、KSP |
| 网络 | OkHttp、SSE |
| 图片 | Coil 3 |
| 文件选择 | Android Photo Picker、系统相机 |
| 构建 | Gradle 8.14.3、Android Gradle Plugin 8.12.3 |

## 开始使用

### 环境要求

- Android Studio Ladybug 或更高版本
- JDK 17
- Android SDK 35
- Android 7.0（API 24）或更高版本

### 构建 APK

```powershell
.\gradlew.bat :app:assembleDebug
```

生成文件位于 `app/build/outputs/apk/debug/app-debug.apk`。

### 配置 API Key

1. 安装并打开应用。
2. 点击顶部右侧按钮打开 API Key 设置。
3. 输入 DeepSeek API Key 并保存。
4. 返回聊天页面发送文字、图片或文件。

API Key 使用 AndroidX Security Crypto 加密保存，不写入源码、资源文件或日志。

## 附件流程

系统选择器返回 Uri 后，应用会立即将文件复制到 `filesDir/attachments`，数据库只保存
附件元数据和关联关系。发送消息时，附件先上传到 DeepSeek Files API，再在消息内容中
通过 `file_id` 引用。图片和文件都可以在发送前删除，图片点击后可查看原图。

## 代码规范

源码遵循仓库中的 `CODE_STYLE_GUIDE.md`，主要约束包括文件职责说明、职责分区、
一行一个动作、合理空行、跨文件导航注释，以及通常不超过 100 字符的行宽。

## 发布下载

稳定版本与 APK 文件请前往 [Releases](https://github.com/NostalgiaIm/dsh-rebu-app/releases)。

## 许可证

本项目使用 [Apache License 2.0](LICENSE)。

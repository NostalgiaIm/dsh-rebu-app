/**
 * 文件职责：应用入口，连接 Compose 界面与聊天 ViewModel。
 *
 * 依赖：
 * - ChatScreen → 功能页面结构
 * - ChatViewModel → 输入框与附件状态
 *
 * 入口：
 * - Android 系统通过 MainActivity.onCreate() 启动应用
 */

package com.dsh.deepseek.rebu

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.dsh.deepseek.rebu.feature.chat.ChatScreen
import com.dsh.deepseek.rebu.feature.chat.ChatViewModel
import com.dsh.deepseek.rebu.ui.theme.DeepSeekTheme

/* ========================================================================== */
/* §1 Activity                                                                */
/* ========================================================================== */

/**
 * DeepSeek 原生客户端入口。
 *
 * UI 状态全部交给 ViewModel，Activity 只负责安装 Compose 内容，
 * 这样屏幕旋转或进程恢复时不会把业务逻辑塞进生命周期回调。
 */
class MainActivity : ComponentActivity() {

    private val chatViewModel: ChatViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            DeepSeekTheme {
                ChatScreen(viewModel = chatViewModel)
            }
        }
    }
}

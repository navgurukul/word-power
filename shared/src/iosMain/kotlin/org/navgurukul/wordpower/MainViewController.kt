package org.navgurukul.wordpower

import androidx.compose.ui.window.ComposeUIViewController
import org.navgurukul.wordpower.ui.App
import org.navgurukul.wordpower.ui.WordPowerTheme
import platform.UIKit.UIViewController

private val vm by lazy { AppViewModel(IosHost()) }

/** The whole app, for the iPhone's window (iosApp/WordPower/WordPowerApp.swift). */
@Suppress("FunctionName", "unused")
fun MainViewController(): UIViewController = ComposeUIViewController { WordPowerTheme { App(vm) } }

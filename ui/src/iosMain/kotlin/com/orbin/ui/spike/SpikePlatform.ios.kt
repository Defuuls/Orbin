package com.orbin.ui.spike

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.value
import platform.UIKit.UIScreen
import platform.darwin.KERN_SUCCESS
import platform.darwin.TASK_VM_INFO
import platform.darwin.integer_tVar
import platform.darwin.mach_msg_type_number_tVar
import platform.darwin.mach_task_self_
import platform.darwin.task_info
import platform.darwin.task_vm_info_data_t

/** 120 on ProMotion devices, since the app opts in with CADisableMinimumFrameDurationOnPhone. */
@Composable
internal actual fun rememberRefreshHz(): Float = remember { UIScreen.mainScreen.maximumFramesPerSecond.toFloat() }

/** Physical footprint: the number iOS uses to decide when to end the app, and Xcode's gauge. */
@OptIn(ExperimentalForeignApi::class)
internal actual fun currentMemoryBytes(): Long =
    memScoped {
        val info = alloc<task_vm_info_data_t>()
        val count = alloc<mach_msg_type_number_tVar>()
        count.value = (sizeOf<task_vm_info_data_t>() / sizeOf<integer_tVar>()).convert()
        val result = task_info(mach_task_self_, TASK_VM_INFO.convert(), info.ptr.reinterpret(), count.ptr)
        if (result == KERN_SUCCESS) info.phys_footprint.toLong() else 0L
    }

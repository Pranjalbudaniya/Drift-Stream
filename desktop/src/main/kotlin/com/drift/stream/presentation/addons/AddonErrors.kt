package com.drift.stream.presentation.addons

import com.drift.stream.domain.model.AppError
import com.drift.stream.resources.Res
import com.drift.stream.resources.error_addon_http
import com.drift.stream.resources.error_addon_invalid_url
import com.drift.stream.resources.error_addon_network
import com.drift.stream.resources.error_addon_not_found
import com.drift.stream.resources.error_addon_parse
import com.drift.stream.resources.error_addon_timeout
import com.drift.stream.resources.error_addon_unknown

fun AppError.toUserMessage(): AddonErrorText =
    when (this) {
        is AppError.Network -> AddonErrorText(Res.string.error_addon_network)
        is AppError.Timeout -> AddonErrorText(Res.string.error_addon_timeout)
        is AppError.NotFound -> AddonErrorText(Res.string.error_addon_not_found)
        is AppError.Parse -> AddonErrorText(Res.string.error_addon_parse)
        is AppError.InvalidUrl -> AddonErrorText(Res.string.error_addon_invalid_url)
        is AppError.Http -> AddonErrorText(Res.string.error_addon_http, listOf(code))
        is AppError.Unknown -> AddonErrorText(Res.string.error_addon_unknown)
    }

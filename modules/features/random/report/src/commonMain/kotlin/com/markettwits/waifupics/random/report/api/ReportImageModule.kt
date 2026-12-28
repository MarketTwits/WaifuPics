package com.markettwits.waifupics.random.report.api

import com.markettwits.waifupics.random.cloud.nekoServiceCloudModule
import com.markettwits.waifupics.random.report.impl.ReportImageViewModelBase
import com.markettwits.waifupics.random.report.impl.ReportedImageMapper
import com.markettwits.waifupics.result.HandleNetworkResult
import com.markettwits.waifupics.result.NetworkExceptionMapper
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val reportImageModule = module {
    includes(nekoServiceCloudModule)
    singleOf(::ReportImageViewModelBase) bind ReportImageViewModel::class
    singleOf(::ReportedImageMapper)
    single<HandleNetworkResult> {
        HandleNetworkResult.Base(NetworkExceptionMapper())
    }
}
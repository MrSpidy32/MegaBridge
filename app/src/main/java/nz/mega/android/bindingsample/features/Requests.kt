package nz.mega.android.bindingsample.features

import nz.mega.sdk.*

abstract class RequestCallback : MegaRequestListenerInterface {
    override fun onRequestStart(api: MegaApiJava, request: MegaRequest) = Unit
    override fun onRequestUpdate(api: MegaApiJava, request: MegaRequest) = Unit
    override fun onRequestTemporaryError(api: MegaApiJava, request: MegaRequest, e: MegaError) = Unit
}

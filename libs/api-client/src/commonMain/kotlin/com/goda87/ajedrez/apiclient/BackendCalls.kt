package com.goda87.ajedrez.apiclient

import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody

// The shape of every backend call: as one profile ([token]), errors turned into ApiException.

internal suspend inline fun <reified T> ApiClient.getAs(token: String, path: String): T =
    backendCall { http.get(path) { bearerAuth(token) }.body() }

internal suspend inline fun <reified B, reified T> ApiClient.postAs(token: String, path: String, body: B): T =
    backendCall {
        http.post(path) {
            bearerAuth(token)
            setBody(body)
        }.body()
    }

internal suspend inline fun <reified T> ApiClient.postEmptyAs(token: String, path: String): T =
    backendCall { http.post(path) { bearerAuth(token) }.body() }

internal suspend inline fun <reified T> ApiClient.deleteAs(token: String, path: String): T =
    backendCall { http.delete(path) { bearerAuth(token) }.body() }

internal suspend inline fun <reified B, reified T> ApiClient.patchAs(token: String, path: String, body: B): T =
    backendCall {
        http.patch(path) {
            bearerAuth(token)
            setBody(body)
        }.body()
    }

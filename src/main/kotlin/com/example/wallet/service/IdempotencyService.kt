package com.example.wallet.service

import com.example.wallet.domain.IdempotentRequest
import com.example.wallet.exception.DuplicateRequestException
import com.example.wallet.repository.IdempotentRequestRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

@Service
class IdempotencyService(
    private val repository: IdempotentRequestRepository
) {
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun startRequest(key: String): RequestResult {
        val existing = repository.findById(key)
        if (existing.isPresent) {
            val req = existing.get()
            return when (req.status) {
                "PENDING" -> throw DuplicateRequestException("Request is currently being processed: $key")
                "COMPLETED" -> RequestResult.Completed(req.responseBody ?: "")
                "FAILED" -> RequestResult.Completed(req.responseBody ?: "") // Return cached error response
                else -> throw IllegalStateException("Unknown request status: ${req.status}")
            }
        }
        val newReq = IdempotentRequest(
            idempotencyKey = key,
            status = "PENDING",
            responseBody = null
        )
        repository.saveAndFlush(newReq)
        return RequestResult.New
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun completeRequest(key: String, responseBody: String) {
        repository.findById(key).ifPresent { req ->
            req.complete(responseBody)
            repository.saveAndFlush(req)
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun failRequest(key: String, errorBody: String) {
        repository.findById(key).ifPresent { req ->
            req.fail(errorBody)
            repository.saveAndFlush(req)
        }
    }
}

sealed interface RequestResult {
    object New : RequestResult
    data class Completed(val cachedResponse: String) : RequestResult
}

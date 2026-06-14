package com.example.wallet.domain

import jakarta.persistence.*
import java.time.LocalDateTime

@Entity
@Table(name = "idempotent_requests")
class IdempotentRequest(
    @Id
    val idempotencyKey: String,

    @Column(nullable = false)
    var status: String, // PENDING, COMPLETED, FAILED

    @Column(columnDefinition = "TEXT")
    var responseBody: String?,

    @Column(nullable = false)
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now()
) {
    fun complete(response: String) {
        this.status = "COMPLETED"
        this.responseBody = response
        this.updatedAt = LocalDateTime.now()
    }

    fun fail(response: String) {
        this.status = "FAILED"
        this.responseBody = response
        this.updatedAt = LocalDateTime.now()
    }
}

package com.example.wallet

import com.example.wallet.exception.InsufficientBalanceException
import com.example.wallet.service.WalletService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import java.math.BigDecimal
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

@SpringBootTest
class WalletConcurrencyTest {

    @Autowired
    lateinit var walletService: WalletService

    @Test
    fun `test concurrent transfers from same wallet enforce strict balance integrity`() {
        // Create wallets. 
        // Note: Do NOT run this test under @Transactional at the class level because
        // we want threads to commit their transactions to the DB to test actual pessimistic lock behavior.
        val w1 = walletService.createWallet("concurrent-sender", "USD", BigDecimal("100.00"))
        val w2 = walletService.createWallet("concurrent-receiver", "USD", BigDecimal("0.00"))

        val numThreads = 10
        val transferAmount = BigDecimal("15.00")
        val executor = Executors.newFixedThreadPool(numThreads)
        val latch = CountDownLatch(1)
        val endLatch = CountDownLatch(numThreads)

        val successCount = AtomicInteger(0)
        val failureCount = AtomicInteger(0)

        for (i in 0 until numThreads) {
            executor.submit {
                try {
                    latch.await() // Wait for start signal to trigger simultaneous requests
                    walletService.transfer(w1.id, w2.id, transferAmount, "Concurrent Transfer $i")
                    successCount.incrementAndGet()
                } catch (e: InsufficientBalanceException) {
                    failureCount.incrementAndGet()
                } catch (e: Exception) {
                    println("Unexpected error: ${e.message}")
                    failureCount.incrementAndGet()
                } finally {
                    endLatch.countDown()
                }
            }
        }

        // Release all threads at once
        latch.countDown()
        
        // Wait for all threads to complete
        endLatch.await()
        executor.shutdown()

        // 100 / 15 = 6.666, so exactly 6 transfers should succeed, and 4 should fail.
        assertEquals(6, successCount.get(), "Exactly 6 transfers should succeed")
        assertEquals(4, failureCount.get(), "Exactly 4 transfers should fail due to insufficient balance")

        val senderWallet = walletService.getWallet(w1.id)
        val receiverWallet = walletService.getWallet(w2.id)

        // Sender balance: 100 - (6 * 15) = 10
        assertEquals(0, BigDecimal("10.00").compareTo(senderWallet.balance), "Sender balance should be exactly 10.00")
        // Receiver balance: 0 + (6 * 15) = 90
        assertEquals(0, BigDecimal("90.00").compareTo(receiverWallet.balance), "Receiver balance should be exactly 90.00")

        // Run integrity audits
        val senderAudit = walletService.auditWallet(w1.id)
        assertTrue(senderAudit.integrityMatches, "Sender wallet ledger should balance")
        val receiverAudit = walletService.auditWallet(w2.id)
        assertTrue(receiverAudit.integrityMatches, "Receiver wallet ledger should balance")
    }
}

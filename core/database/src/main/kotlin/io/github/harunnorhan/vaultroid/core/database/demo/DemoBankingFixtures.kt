package io.github.harunnorhan.vaultroid.core.database.demo

import io.github.harunnorhan.vaultroid.core.domain.banking.Account
import io.github.harunnorhan.vaultroid.core.domain.banking.AccountId
import io.github.harunnorhan.vaultroid.core.domain.banking.CurrencyCode
import io.github.harunnorhan.vaultroid.core.domain.banking.Money
import io.github.harunnorhan.vaultroid.core.domain.banking.Transaction
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory.Fee
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory.Purchase
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionCategory.Transfer
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionId
import io.github.harunnorhan.vaultroid.core.domain.banking.TransactionStatus
import java.time.Instant

/** Synthetic snapshots with zero opening balances and one pending hold on Everyday. */
internal class DemoBankingFixtures(private val ownerId: String) {
    private val funding = Instant.parse("2026-11-30T08:00:00Z")
    private val spending = Instant.parse("2026-12-01T09:15:00.123456789Z")
    private val snapshot = Instant.parse("2026-12-01T10:00:00Z")

    private val everyday = account("everyday", "Everyday", CurrencyCode.TRY, 87_000, 85_000)
    private val savings = account("savings", "Savings", CurrencyCode.TRY, 40_000, null)
    private val travel = account("travel", "Travel", CurrencyCode.EUR, 16_500, 16_500)
    private val reserve = account("reserve", "Reserve", CurrencyCode.USD, 29_900, 29_900)

    val accounts: List<Account> = listOf(everyday, savings, travel, reserve)
    val transactions: List<Transaction> = listOf(
        everyday.entry("everyday-01", 100_000, Transfer, funding),
        everyday.entry("everyday-02", -12_500, Purchase, spending, "Fable Market"),
        everyday.entry("everyday-03", -500, Fee, spending),
        everyday.entry("everyday-04", -2_000, Purchase, null, "Mica Bakery"),
        savings.entry("savings-01", 40_000, Transfer, funding),
        travel.entry("travel-01", 20_000, Transfer, funding),
        travel.entry("travel-02", -3_500, Purchase, spending, "Orbit Ferry"),
        reserve.entry("reserve-01", 30_000, Transfer, funding),
        reserve.entry("reserve-02", -100, Fee, spending),
    )

    private fun account(
        id: String,
        label: String,
        currency: CurrencyCode,
        booked: Long,
        available: Long?,
    ) = Account(
        id = AccountId("demo-bank", id),
        ownerId = ownerId,
        label = label,
        currency = currency,
        bookedBalance = Money(booked, currency),
        availableBalance = available?.let { Money(it, currency) },
        updatedAt = snapshot,
    )

    private fun Account.entry(
        value: String,
        minor: Long,
        category: TransactionCategory,
        bookedAt: Instant?,
        merchant: String? = null,
    ) = Transaction(
        id = TransactionId(id, value),
        amount = Money(minor, currency),
        category = category,
        status = if (bookedAt == null) TransactionStatus.Pending else TransactionStatus.Booked,
        merchant = merchant,
        providerReference = bookedAt?.let { "demo-$value" },
        bookedAt = bookedAt,
    )
}

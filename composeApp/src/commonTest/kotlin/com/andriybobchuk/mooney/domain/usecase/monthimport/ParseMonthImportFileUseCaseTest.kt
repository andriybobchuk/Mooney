package com.andriybobchuk.mooney.domain.usecase.monthimport

import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.MonthImportParseError
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.MonthImportParseOutcome
import com.andriybobchuk.mooney.mooney.domain.usecase.monthimport.ParseMonthImportFileUseCase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ParseMonthImportFileUseCaseTest {

    private val sut = ParseMonthImportFileUseCase()

    @Test
    fun `valid file parses with rows and ignores unknown keys`() {
        val outcome = sut(
            """
            {"format":"mooney-month-import","formatVersion":1,"month":"2026-11","account":"VeloBank",
             "somethingNew": 42,
             "transactions":[{"date":"2026-11-02","type":"expense","amount":12.5,"category":"groceries","extra":true}]}
            """.trimIndent()
        )
        val success = assertIs<MonthImportParseOutcome.Success>(outcome)
        assertEquals("2026-11", success.file.month)
        assertEquals(1, success.file.transactions.size)
        assertEquals("groceries", success.file.transactions.first().category)
    }

    @Test
    fun `garbage is not json`() {
        val outcome = sut("this is not json")
        assertEquals(MonthImportParseOutcome.Failure(MonthImportParseError.NOT_JSON), outcome)
    }

    @Test
    fun `backup export file is rejected as wrong format`() {
        val outcome = sut("""{"exportVersion":8,"transactions":[]}""")
        assertEquals(MonthImportParseOutcome.Failure(MonthImportParseError.WRONG_FORMAT), outcome)
    }

    @Test
    fun `newer format version is rejected`() {
        val outcome = sut(file(version = 2))
        assertEquals(MonthImportParseOutcome.Failure(MonthImportParseError.UNSUPPORTED_VERSION), outcome)
    }

    @Test
    fun `bad month string is rejected`() {
        assertEquals(
            MonthImportParseOutcome.Failure(MonthImportParseError.BAD_MONTH),
            sut(file(month = "2026-13"))
        )
        assertEquals(
            MonthImportParseOutcome.Failure(MonthImportParseError.BAD_MONTH),
            sut(file(month = "November 2026"))
        )
    }

    @Test
    fun `file without rows is rejected`() {
        val outcome = sut(file(rows = ""))
        assertEquals(MonthImportParseOutcome.Failure(MonthImportParseError.EMPTY), outcome)
    }

    private fun file(
        version: Int = 1,
        month: String = "2026-11",
        rows: String = """{"date":"2026-11-02","type":"expense","amount":1.0,"category":"groceries"}"""
    ) = """{"format":"mooney-month-import","formatVersion":$version,"month":"$month","transactions":[$rows]}"""
}

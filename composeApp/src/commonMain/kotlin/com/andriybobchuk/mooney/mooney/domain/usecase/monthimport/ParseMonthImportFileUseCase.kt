package com.andriybobchuk.mooney.mooney.domain.usecase.monthimport

import com.andriybobchuk.mooney.mooney.domain.monthimport.ImportMonth
import com.andriybobchuk.mooney.mooney.domain.monthimport.MonthImportFile
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

enum class MonthImportParseError {
    NOT_JSON,
    WRONG_FORMAT,
    UNSUPPORTED_VERSION,
    BAD_MONTH,
    EMPTY
}

sealed interface MonthImportParseOutcome {
    data class Success(val file: MonthImportFile) : MonthImportParseOutcome
    data class Failure(val error: MonthImportParseError) : MonthImportParseOutcome
}

/**
 * Turns raw file text into a [MonthImportFile], rejecting anything that is
 * not a well-formed single-month import. Pure: no IO, no DB.
 */
class ParseMonthImportFileUseCase {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    operator fun invoke(content: String): MonthImportParseOutcome {
        val file = try {
            json.decodeFromString<MonthImportFile>(content)
        } catch (ignored: SerializationException) {
            return MonthImportParseOutcome.Failure(MonthImportParseError.NOT_JSON)
        } catch (ignored: IllegalArgumentException) {
            return MonthImportParseOutcome.Failure(MonthImportParseError.NOT_JSON)
        }
        return when {
            file.format != MonthImportFile.FORMAT ->
                MonthImportParseOutcome.Failure(MonthImportParseError.WRONG_FORMAT)
            file.formatVersion > MonthImportFile.SUPPORTED_VERSION ->
                MonthImportParseOutcome.Failure(MonthImportParseError.UNSUPPORTED_VERSION)
            ImportMonth.parse(file.month) == null ->
                MonthImportParseOutcome.Failure(MonthImportParseError.BAD_MONTH)
            file.transactions.isEmpty() ->
                MonthImportParseOutcome.Failure(MonthImportParseError.EMPTY)
            else -> MonthImportParseOutcome.Success(file)
        }
    }
}

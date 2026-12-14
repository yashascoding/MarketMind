package com.example.marketmind.ui.common

enum class ErrorType {
    UNAUTHORIZED,        // 401 or missing/expired Firebase session
    FORBIDDEN,           // 403 disabled/unverified account
    NO_INTERNET,
    TIMEOUT,
    BACKEND_UNAVAILABLE, // 5xx or connection refused
    API_ERROR,           // other 4xx with status code/message
    PARSE_ERROR,         // unexpected JSON format
    EMPTY                // no data returned
}

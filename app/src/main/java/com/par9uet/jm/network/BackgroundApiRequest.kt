package com.par9uet.jm.network

/**
 * Retrofit request marker for bounded, non-foreground homepage work.
 * It does not alter the request URL or server; it only preserves a shared
 * foreground Retrofit dispatcher slot.
 */
class BackgroundApiRequest

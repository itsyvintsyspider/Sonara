package io.github.itsyvintsyspider.sonara.setup;

interface IGrantService {
    /** Reserved Shizuku transaction that ends the service process. */
    void destroy() = 16777114;

    /** Grants DUMP to Sonara. Returns an empty string on success, otherwise the error. */
    String grantDump() = 1;
}

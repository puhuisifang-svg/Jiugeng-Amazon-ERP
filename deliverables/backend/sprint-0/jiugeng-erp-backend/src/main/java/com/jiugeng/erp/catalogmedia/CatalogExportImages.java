package com.jiugeng.erp.catalogmedia;

import java.util.Optional;

/** Read-only thumbnail export for server-owned product snapshots; never fetches a user-supplied URL. */
public interface CatalogExportImages {
    Optional<byte[]> thumbnail(String imageId,String cachedUrl);
}

package com.jiugeng.erp.watch;

import com.jiugeng.erp.catalogmedia.JdbcExternalImageSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class WatchExternalImages extends JdbcExternalImageSource {
    WatchExternalImages(JdbcClient jdbc){super(jdbc,"watch.read","SELECT p.image_url url FROM watch_presence p JOIN watch_store s ON s.id=p.store_id WHERE s.removed=FALSE",false);}
}

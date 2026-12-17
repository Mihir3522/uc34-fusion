package com.amnex.uc34.ingestion.device;

import com.amnex.uc34.ingestion.config.IngestProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Provisions the demo fleet's devices from DEVICE_BOOTSTRAP_SECRET (only hashes are stored). */
@Component
public class DeviceBootstrap implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(DeviceBootstrap.class);

    private final DeviceRepository repo;
    private final DeviceAuthService auth;
    private final IngestProperties props;

    public DeviceBootstrap(DeviceRepository repo, DeviceAuthService auth, IngestProperties props) {
        this.repo = repo;
        this.auth = auth;
        this.props = props;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (props.bootstrapSecret() == null || props.bootstrapSecret().isBlank() || props.bootstrapAssets() == null) {
            LOG.info("No DEVICE_BOOTSTRAP_SECRET set — skipping device bootstrap");
            return;
        }
        int n = 0;
        for (String asset : props.bootstrapAssets()) {
            String deviceId = "dev-" + asset;
            String hash = DeviceKeys.hash(DeviceKeys.derive(props.bootstrapSecret(), deviceId));
            Device d = repo.findById(deviceId).orElseGet(() -> new Device(deviceId, asset, hash));
            d.setKeyHash(hash);
            repo.save(d);
            auth.evict(deviceId);
            n++;
        }
        LOG.info("Bootstrapped {} devices", n);
    }
}

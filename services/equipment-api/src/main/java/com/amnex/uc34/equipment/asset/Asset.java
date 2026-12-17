package com.amnex.uc34.equipment.asset;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "asset", schema = "equipment")
public class Asset {
    @Id
    @Column(name = "asset_id", length = 32)
    private String assetId;
    @Column(nullable = false, length = 128)
    private String name;
    @Column(name = "asset_type", nullable = false, length = 32)
    private String assetType;
    @Column(length = 64)
    private String site;

    protected Asset() {
    }

    public String getAssetId() { return assetId; }
    public String getName() { return name; }
    public String getAssetType() { return assetType; }
    public String getSite() { return site; }
}

package com.ceng454.market.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Employee {
    private Integer calisanId;
    private String isim;
    private String soyisim;
    private String gorev;
    private Integer yas;
    private BigDecimal maas;
    private LocalDateTime createdAt;

    public Integer getCalisanId() {
        return calisanId;
    }

    public void setCalisanId(Integer calisanId) {
        this.calisanId = calisanId;
    }

    public String getIsim() {
        return isim;
    }

    public void setIsim(String isim) {
        this.isim = isim;
    }

    public String getSoyisim() {
        return soyisim;
    }

    public void setSoyisim(String soyisim) {
        this.soyisim = soyisim;
    }

    public String getGorev() {
        return gorev;
    }

    public void setGorev(String gorev) {
        this.gorev = gorev;
    }

    public Integer getYas() {
        return yas;
    }

    public void setYas(Integer yas) {
        this.yas = yas;
    }

    public BigDecimal getMaas() {
        return maas;
    }

    public void setMaas(BigDecimal maas) {
        this.maas = maas;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}

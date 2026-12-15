
package com.code.backend.dto;

public class CustomerLoginRequest {

    private String mobileNumber;

    public CustomerLoginRequest() {
    }

    public String getMobileNumber() {
        return mobileNumber;
    }

    public void setMobileNumber(String mobileNumber) {
        this.mobileNumber = mobileNumber;
    }
}

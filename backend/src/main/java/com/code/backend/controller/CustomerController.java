
package com.code.backend.controller;

import com.code.backend.dto.CustomerRegisterRequest;
import com.code.backend.dto.CustomerResponse;
import com.code.backend.service.CustomerService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.code.backend.dto.CustomerLoginRequest;
import com.code.backend.dto.CustomerLoginResponse;
@RestController
@RequestMapping("/api/customer")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @PostMapping("/register")
    public ResponseEntity<CustomerResponse> registerCustomer(
            @RequestBody CustomerRegisterRequest request) {

        CustomerResponse response =
                customerService.registerCustomer(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/login")
    public ResponseEntity<CustomerLoginResponse> loginCustomer(
            @RequestBody CustomerLoginRequest request) {

        CustomerLoginResponse response =
                customerService.loginCustomer(request.getMobileNumber());

        return ResponseEntity.ok(response);
    }

}

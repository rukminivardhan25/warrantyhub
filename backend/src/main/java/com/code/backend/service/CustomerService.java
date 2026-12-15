
package com.code.backend.service;

import com.code.backend.dto.CustomerRegisterRequest;
import com.code.backend.dto.CustomerResponse;
import com.code.backend.entity.Customer;
import com.code.backend.repository.CustomerRepository;
import com.code.backend.service.JwtService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.code.backend.dto.CustomerLoginResponse;
import com.code.backend.entity.Customer;
import org.springframework.security.authentication.BadCredentialsException;
@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final JwtService jwtService;

    public CustomerService(
            CustomerRepository customerRepository,
            JwtService jwtService) {

        this.customerRepository = customerRepository;
        this.jwtService = jwtService;
    }
    @Transactional
    public CustomerResponse registerCustomer(CustomerRegisterRequest request) {

        // Validate required fields
        if (request.getFullName() == null || request.getFullName().isBlank()) {
            throw new IllegalArgumentException("Full name is required");
        }

        if (request.getMobileNumber() == null ||
                !request.getMobileNumber().matches("[0-9]{10}")) {
            throw new IllegalArgumentException("Enter a valid 10-digit mobile number");
        }

        if (request.getHouseNumber() == null || request.getHouseNumber().isBlank()
                || request.getStreet() == null || request.getStreet().isBlank()
                || request.getCity() == null || request.getCity().isBlank()
                || request.getState() == null || request.getState().isBlank()
                || request.getPinCode() == null || request.getPinCode().isBlank()
                || request.getCountry() == null || request.getCountry().isBlank()) {
            throw new IllegalArgumentException("All address fields are required");
        }

        // Check whether mobile number is already registered
        if (customerRepository.existsByMobileNumber(request.getMobileNumber())) {
            throw new IllegalArgumentException("Mobile number is already registered");
        }

        // Create customer entity
        Customer customer = new Customer();

        customer.setFullName(request.getFullName().trim());
        customer.setMobileNumber(request.getMobileNumber());
        customer.setEmail(request.getEmail());
        customer.setHouseNumber(request.getHouseNumber().trim());
        customer.setStreet(request.getStreet().trim());
        customer.setCity(request.getCity().trim());
        customer.setState(request.getState().trim());
        customer.setPinCode(request.getPinCode().trim());
        customer.setCountry(request.getCountry().trim());

        // Save customer in database
        Customer savedCustomer = customerRepository.save(customer);

        // Prepare response
        CustomerResponse response = new CustomerResponse();

        response.setCustomerId(savedCustomer.getCustomerId());
        response.setFullName(savedCustomer.getFullName());
        response.setMobileNumber(savedCustomer.getMobileNumber());
        response.setEmail(savedCustomer.getEmail());
        response.setHouseNumber(savedCustomer.getHouseNumber());
        response.setStreet(savedCustomer.getStreet());
        response.setCity(savedCustomer.getCity());
        response.setState(savedCustomer.getState());
        response.setPinCode(savedCustomer.getPinCode());
        response.setCountry(savedCustomer.getCountry());
        response.setCreatedAt(savedCustomer.getCreatedAt());
        response.setMessage("Customer registered successfully");

        return response;
    }

    public CustomerLoginResponse loginCustomer(String mobileNumber) {

        if (mobileNumber == null ||
                !mobileNumber.matches("[0-9]{10}")) {
            throw new BadCredentialsException("Invalid mobile number");
        }

        Customer customer = customerRepository
                .findByMobileNumber(mobileNumber)
                .orElseThrow(() ->
                        new BadCredentialsException(
                                "Customer is not registered"
                        )
                );

        String token = jwtService.generateToken(customer);

        return new CustomerLoginResponse(
                token,
                "Bearer",
                jwtService.getExpiration() / 1000,
                customer.getCustomerId(),
                customer.getFullName(),
                customer.getMobileNumber()
        );
    }

}

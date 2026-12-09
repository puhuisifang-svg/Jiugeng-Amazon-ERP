package com.jiugeng.erp.customer;

import org.springframework.stereotype.Service;
/** Read-only public boundary for unallocated shipments' customer address defaults. */
@Service
public class CustomerShippingAddressLookup {
    public record ShippingAddress(String recipient,String address) {}
    private final CustomerService customers;
    CustomerShippingAddressLookup(CustomerService customers){this.customers=customers;}
    public ShippingAddress defaults(String customerId){
        if(customerId==null||customerId.isBlank())return new ShippingAddress("","");
        var customer=customers.getCustomer(customerId);
        return customer.addresses().stream().filter(CustomerTypes.Address::defaultAddress).findFirst()
            .or(()->customer.addresses().stream().findFirst())
            .map(a->new ShippingAddress(a.contactPerson(),a.address())).orElse(new ShippingAddress("",""));
    }
}

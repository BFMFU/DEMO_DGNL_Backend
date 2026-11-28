package vn.rikkei.cinemabox.customer;

import java.sql.SQLException;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.ApiException;
import vn.rikkei.cinemabox.common.PageResponse;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;

@Service
@Transactional(readOnly = true)
public class CustomerService {

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @Transactional
    public CustomerResponse create(CreateCustomerRequest request) {
        Customer customer = new Customer();
        customer.setFullName(request.fullName());
        customer.setEmail(request.email());
        customer.setPhone(request.phone());
        customer.setMemberLevel(request.memberLevel());
        try {
            return CustomerResponse.from(customerRepository.saveAndFlush(customer));
        } catch (DataIntegrityViolationException ex) {
            if (ex.getMostSpecificCause() instanceof SQLException sqlException
                    && "23505".equals(sqlException.getSQLState())) {
                throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Email đã được sử dụng");
            }
            throw ex;
        }
    }

    public CustomerResponse getById(Long id) {
        return customerRepository.findById(id).map(CustomerResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + id));
    }

    public PageResponse<CustomerResponse> list(int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "page phải từ 0 và size phải từ 1 đến 50");
        }

        PageRequest pageable = PageRequest.of(page, size, Sort.by("id").ascending());
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            // JPA nhận offset kiểu int, nên chỉ cần đếm bản ghi cho trang vượt giới hạn này.
            return PageResponse.from(new PageImpl<CustomerResponse>(List.of(), pageable, customerRepository.count()));
        }
        return PageResponse.from(customerRepository.findAll(pageable).map(CustomerResponse::from));
    }
}

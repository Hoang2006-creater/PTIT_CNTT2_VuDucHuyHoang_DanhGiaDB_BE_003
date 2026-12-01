package vn.rikkei.cinemabox.customer;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.PageResponse;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;

@Service
@Transactional(readOnly = true)
public class CustomerService {
    private final CustomerRepository repo;

    public CustomerService(CustomerRepository repo) {
        this.repo = repo;
    }

    @Transactional
    public CustomerResponse create(CreateCustomerRequest req) {
        if (repo.existsByEmail(req.email())) {
            throw new ConflictException("Email đã tồn tại: " + req.email());
        }
        Customer c = new Customer();
        c.setFullName(req.fullName());
        c.setEmail(req.email());
        c.setPhone(req.phone());
        c.setMemberLevel(req.memberLevel() == null ? "STANDARD" : req.memberLevel());
        return CustomerResponse.from(repo.save(c));
    }

    public CustomerResponse getById(Long id) {
        Customer c = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + id));
        return CustomerResponse.from(c);
    }

    public PageResponse<CustomerResponse> list(int page, int size) {
        if (page < 0 || size < 1 || size > 30) {
            throw new BadRequestException("Phân trang không hợp lệ");
        }
        return PageResponse.from(
                repo.findAll(PageRequest.of(page, size, Sort.by("email").ascending()))
                        .map(CustomerResponse::from)
        );
    }
}



package demo.orders;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<PurchaseOrder, Long> {

    @Query("""
            select distinct o from PurchaseOrder o
            left join fetch o.items i left join fetch i.product
            order by o.id
            """)
    List<PurchaseOrder> findAllWithItems();

    @Query("""
            select distinct o from PurchaseOrder o
            left join fetch o.items i left join fetch i.product
            where o.clientReference = :reference
            """)
    Optional<PurchaseOrder> findByReference(@Param("reference") String reference);
}

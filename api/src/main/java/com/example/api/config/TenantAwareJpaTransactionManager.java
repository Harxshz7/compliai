package com.example.api.config;

import java.util.UUID;

import jakarta.persistence.EntityManagerFactory;

import org.hibernate.Filter;
import org.hibernate.Session;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.example.api.security.TenantContext;

/**
 * Enables the Hibernate tenant filter on the session bound to each transaction,
 * so repository queries are scoped to the tenant from the JWT without every
 * query spelling out the predicate.
 */
public class TenantAwareJpaTransactionManager extends JpaTransactionManager {

    public TenantAwareJpaTransactionManager(EntityManagerFactory entityManagerFactory) {
        super(entityManagerFactory);
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
        super.doBegin(transaction, definition);

        UUID tenantId = TenantContext.getTenantId();
        if (tenantId == null) {
            return;
        }
        EntityManagerHolder holder =
                (EntityManagerHolder) TransactionSynchronizationManager.getResource(getEntityManagerFactory());
        if (holder == null) {
            return;
        }
        Session session = holder.getEntityManager().unwrap(Session.class);
        Filter filter = session.enableFilter(TenantContext.FILTER_NAME);
        filter.setParameter("tenantId", tenantId);
    }
}

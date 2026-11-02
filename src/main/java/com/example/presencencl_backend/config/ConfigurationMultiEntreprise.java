package com.example.presencencl_backend.config;

import jakarta.servlet.DispatcherType;
import org.hibernate.cfg.MultiTenancySettings;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.boot.jpa.autoconfigure.EntityManagerFactoryDependsOnPostProcessor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import javax.sql.DataSource;

/**
 * Branchement du cloisonnement par entreprise :
 * <ul>
 *     <li>Hibernate lit l'entreprise courante via {@link ResolveurEntrepriseCourante} ;</li>
 *     <li>{@link FiltreContexteEntreprise} vide le contexte avant tous les autres filtres (y compris Spring Security) ;</li>
 *     <li>{@link GardeSchemaMonoEntreprise} s'execute avant la creation de l'EntityManagerFactory (donc avant
 *         que {@code ddl-auto=update} ne touche au schema).</li>
 * </ul>
 */
@Configuration
public class ConfigurationMultiEntreprise {

    static final String NOM_GARDE = "gardeSchemaMonoEntreprise";

    @Bean
    public HibernatePropertiesCustomizer resolveurEntrepriseHibernate() {
        return proprietes -> proprietes.put(MultiTenancySettings.MULTI_TENANT_IDENTIFIER_RESOLVER,
                new ResolveurEntrepriseCourante());
    }

    @Bean
    public FilterRegistrationBean<FiltreContexteEntreprise> filtreContexteEntreprise() {
        FilterRegistrationBean<FiltreContexteEntreprise> enregistrement =
                new FilterRegistrationBean<>(new FiltreContexteEntreprise());
        enregistrement.setOrder(Ordered.HIGHEST_PRECEDENCE);
        enregistrement.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR);
        enregistrement.addUrlPatterns("/*");
        return enregistrement;
    }

    @Bean(NOM_GARDE)
    public GardeSchemaMonoEntreprise gardeSchemaMonoEntreprise(DataSource dataSource) {
        return new GardeSchemaMonoEntreprise(dataSource);
    }

    /** Statique : post-processeur de fabrique, enregistre avant les autres beans. */
    @Bean
    public static EntityManagerFactoryDependsOnPostProcessor entityManagerFactoryApresGarde() {
        return new EntityManagerFactoryDependsOnPostProcessor(NOM_GARDE);
    }
}

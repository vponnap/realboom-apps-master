package com.matrimonial.api.service.search;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.repository.ProfileRepository;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

/**
 * Wraps whichever {@link ProfileRepository} backend is active (Mongo or JPA) so every saved profile is published to the
 * search index, without each service that changes a profile (create, edit, review, photos, account deletion) having to
 * remember to. Only {@code save} is intercepted; everything else passes straight through.
 */
@Component
public class IndexingProfileRepositoryPostProcessor implements BeanPostProcessor, BeanFactoryAware {

    private BeanFactory beanFactory;

    @Override
    public void setBeanFactory(BeanFactory beanFactory) throws BeansException {
        this.beanFactory = beanFactory;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (!(bean instanceof ProfileRepository delegate) || Proxy.isProxyClass(bean.getClass())) {
            return bean;
        }
        return Proxy.newProxyInstance(ProfileRepository.class.getClassLoader(), new Class<?>[] {ProfileRepository.class},
                (proxy, method, args) -> {
                    Object result;
                    try {
                        result = method.invoke(delegate, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                    if ("save".equals(method.getName()) && result instanceof Profile saved) {
                        beanFactory.getBean(ProfileIndexer.class).index(saved);
                    }
                    return result;
                });
    }
}

package com.axonbase.jdbc;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;

/**
 * Fábrica de proxies JDBC. Métodos não implementados no delegate
 * lançam {@link SQLFeatureNotSupportedException}.
 */
public final class JdbcProxy {

    private JdbcProxy() {}

    @SuppressWarnings("unchecked")
    public static <T> T create(Class<T> iface, Object delegate) {
        return (T) Proxy.newProxyInstance(
            iface.getClassLoader(),
            new Class<?>[]{iface},
            new Handler(delegate));
    }

    private record Handler(Object delegate) implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (args != null && args.length == 1 && args[0] instanceof Class<?> wanted) {
                if (method.getName().equals("isWrapperFor")) return wanted.isInstance(proxy);
                if (method.getName().equals("unwrap")) {
                    if (wanted.isInstance(proxy)) return wanted.cast(proxy);
                    throw new SQLException("not a wrapper for " + wanted.getName());
                }
            }
            try {
                Method real = delegate.getClass().getMethod(method.getName(), method.getParameterTypes());
                return real.invoke(delegate, args);
            } catch (InvocationTargetException e) {
                // quem chama o driver espera a SQLException, não o invólucro da reflexão
                throw e.getCause();
            } catch (NoSuchMethodException e) {
                throw new SQLFeatureNotSupportedException(
                    "method " + method.getName() + " not supported by this driver");
            }
        }
    }
}
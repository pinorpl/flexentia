package com.flexentia.dynamicmodel.infrastructure.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuración de RabbitMQ para el Dynamic Model Service.
 *
 * Topología:
 *   dynamic.updates (exchange) ──► dynamic.records.queue ──► DynamicRecordIndexer
 *                                         │ (x-dead-letter-exchange)
 *                                         ▼ (tras max reintentos)
 *                               dynamic.dlx.exchange ──► dynamic.records.dlq
 *
 * Flujo de fallo: si DynamicRecordIndexer lanza excepción, Spring AMQP reintenta
 * N veces (configurado en application.yml). Al agotar los reintentos, el mensaje
 * es rechazado con requeue=false y RabbitMQ lo enruta al DLX.
 */
@Configuration
public class RabbitMQConfig {

    public static final String EXCHANGE_NAME              = "dynamic.updates";
    public static final String ROUTING_KEY_RECORD_CREATED = "dynamic.record.created";
    public static final String QUEUE_NAME                 = "dynamic.records.queue";

    public static final String DLX_EXCHANGE_NAME = "dynamic.dlx.exchange";
    public static final String DLQ_NAME          = "dynamic.records.dlq";

    private static final String ROUTING_KEY_PATTERN = "dynamic.record.#";
    // Routing key usada al enrutar mensajes muertos al DLX
    private static final String DLQ_ROUTING_KEY    = "dynamic.record.dlq";

    // ── Exchange principal ────────────────────────────────────────────────────

    @Bean
    public TopicExchange dynamicUpdatesExchange() {
        return new TopicExchange(EXCHANGE_NAME, true, false);
    }

    // ── Dead Letter Exchange + Dead Letter Queue ───────────────────────────────

    /** Exchange que recibe mensajes rechazados tras agotar los reintentos. */
    @Bean
    public TopicExchange dynamicDlxExchange() {
        return new TopicExchange(DLX_EXCHANGE_NAME, true, false);
    }

    /** Cola donde terminan los mensajes fallidos para revisión o reprocesamiento manual. */
    @Bean
    public Queue dynamicRecordsDlq() {
        return QueueBuilder.durable(DLQ_NAME).build();
    }

    /** Binding DLQ ← DLX con wildcard '#': captura cualquier routing key muerta. */
    @Bean
    public Binding dynamicDlqBinding(Queue dynamicRecordsDlq,
                                     TopicExchange dynamicDlxExchange) {
        return BindingBuilder.bind(dynamicRecordsDlq)
            .to(dynamicDlxExchange)
            .with("#");
    }

    // ── Cola principal y binding ──────────────────────────────────────────────

    /**
     * Cola durable con Dead Letter Exchange configurado.
     * Cuando un mensaje es rechazado (requeue=false), RabbitMQ lo reenvía
     * automáticamente a {@code dynamic.dlx.exchange}.
     */
    @Bean
    public Queue dynamicRecordsQueue() {
        return QueueBuilder.durable(QUEUE_NAME)
            .withArgument("x-dead-letter-exchange", DLX_EXCHANGE_NAME)
            .withArgument("x-dead-letter-routing-key", DLQ_ROUTING_KEY)
            .build();
    }

    @Bean
    public Binding dynamicRecordsBinding(Queue dynamicRecordsQueue,
                                         TopicExchange dynamicUpdatesExchange) {
        return BindingBuilder.bind(dynamicRecordsQueue)
            .to(dynamicUpdatesExchange)
            .with(ROUTING_KEY_PATTERN);
    }

    // ── Conversores ───────────────────────────────────────────────────────────

    /**
     * Conversor JSON con TypePrecedence.INFERRED.
     *
     * Con INFERRED, el receptor ignora el header __TypeId__ del mensaje y usa
     * el tipo del parámetro del listener como tipo destino de la deserialización.
     * Esto permite que DynamicRecordIndexer reciba DynamicRecordMessage aunque
     * el publicador haya enviado un RecordCreatedEvent.
     *
     * Spring Boot AMQP auto-configura este bean tanto en RabbitTemplate
     * como en SimpleRabbitListenerContainerFactory.
     */
    @Bean
    public Jackson2JsonMessageConverter messageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        converter.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        return converter;
    }

    /**
     * Solo se crea cuando hay un ConnectionFactory disponible (es decir, cuando
     * RabbitAutoConfiguration está activa). En tests, donde se excluye dicha
     * autoconfiguración, este bean no se registra y RecordEventPublisher se mockea.
     */
    @Bean
    @ConditionalOnBean(ConnectionFactory.class)
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         Jackson2JsonMessageConverter messageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter);
        return template;
    }
}

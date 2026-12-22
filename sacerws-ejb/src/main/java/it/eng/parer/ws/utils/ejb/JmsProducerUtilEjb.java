/*
 * Engineering Ingegneria Informatica S.p.A.
 *
 * Copyright (C) 2023 Regione Emilia-Romagna <p/> This program is free software: you can
 * redistribute it and/or modify it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the License, or (at your option)
 * any later version. <p/> This program is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A
 * PARTICULAR PURPOSE. See the GNU Affero General Public License for more details. <p/> You should
 * have received a copy of the GNU Affero General Public License along with this program. If not,
 * see <https://www.gnu.org/licenses/>.
 */

/*
 * To change this license header, choose License Headers in Project Properties. To change this
 * template file, choose Tools | Templates and open the template in the editor.
 */
package it.eng.parer.ws.utils.ejb;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import it.eng.parer.entity.VrsOutboxEvent;
import it.eng.parer.util.Constants;
import it.eng.parer.util.ejb.help.ConfigurationHelper;
import it.eng.parer.ws.dto.RispostaControlli;
import it.eng.parer.ws.utils.Costanti;
import it.eng.parer.ws.utils.ParametroApplDB;

import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;
import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.JMSException;
import javax.jms.MessageProducer;
import javax.jms.Queue;
import javax.jms.Session;
import javax.jms.TextMessage;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 *
 * @author DiLorenzo_F
 */
@Stateless(mappedName = "JmsProducerUtilEjb")
@LocalBean
public class JmsProducerUtilEjb {

    private static final Logger log = LoggerFactory.getLogger(JmsProducerUtilEjb.class);

    /** Outbox Pattern: tipo aggregato della coda Elenchi da elaborare (→ topic elenchi_da_elab). */
    public static final String AGGREGATE_TYPE_ELENCHI_DA_ELAB = "ELENCHI_DA_ELAB";

    private static final String BROKER_TYPE_KAFKA = "KAFKA";

    @PersistenceContext(unitName = "ParerJPA")
    private EntityManager entityManager;

    @EJB
    private ConfigurationHelper configurationHelper;

    public RispostaControlli inviaMessaggioInFormatoJson(ConnectionFactory connectionFactory,
            Queue queue, Object objectToSerializeInJson, String tipoPayload) {
        RispostaControlli tmpRispostaControlli = new RispostaControlli();
        tmpRispostaControlli.setrBoolean(false);

        try (Connection connection = connectionFactory.createConnection();
                Session session = connection.createSession(true, Session.AUTO_ACKNOWLEDGE);
                MessageProducer messageProducer = session.createProducer(queue)) {
            TextMessage textMessage = session.createTextMessage();
            // app selector
            textMessage.setStringProperty(Costanti.JMSMsgProperties.MSG_K_APP, Constants.SACERWS);
            textMessage.setStringProperty("tipoPayload", tipoPayload);
            ObjectMapper jsonMapper = new ObjectMapper();
            textMessage.setText(jsonMapper.writeValueAsString(objectToSerializeInJson));
            log.debug("JmsProducer [JSON] {}", textMessage.getText());
            messageProducer.send(textMessage);
            log.debug("JmsProducer messaggio inviato");
            tmpRispostaControlli.setrBoolean(true);
        } catch (JMSException ex) {
            tmpRispostaControlli.setCodErr("ERR");
            StringBuilder errorMessage = new StringBuilder();
            errorMessage.append(String.format("Errore nell'invio del messaggio in coda: "))
                    .append(ex.getMessage());
            log.error(errorMessage.toString(), ex);
            tmpRispostaControlli.setDsErr(errorMessage.toString());
            tmpRispostaControlli.setrBoolean(false);

            // Gestione degli errori sulle close()
            for (Throwable suppressed : ex.getSuppressed()) {
                log.error("Errore (trappato) JMS durante la chiusura delle risorse: ", suppressed);
                errorMessage.append("\nErrore (trappato) JMS durante la chiusura delle risorse: ")
                        .append(suppressed.getMessage());
                tmpRispostaControlli.setDsErr(errorMessage.toString());
                tmpRispostaControlli.setrBoolean(false);
            }
        } catch (JsonProcessingException ex) {
            tmpRispostaControlli.setCodErr("ERR");
            tmpRispostaControlli
                    .setDsErr("Errore nella serializzazione in JSON del messaggio per la coda: "
                            + ex.getMessage());
            log.error("Errore nella serializzazione in JSON del messaggio per la coda: ", ex);
            tmpRispostaControlli.setrBoolean(false);
        }
        return tmpRispostaControlli;
    }

    // MAC#27513
    public RispostaControlli manageMessageGroupingInFormatoJson(ConnectionFactory connectionFactory,
            Queue queue, Object objectToSerializeInJson, String tipoPayload, String groupId) {
        RispostaControlli tmpRispostaControlli = new RispostaControlli();
        tmpRispostaControlli.setrBoolean(false);

        try (Connection connection = connectionFactory.createConnection();
                Session session = connection.createSession(true, Session.AUTO_ACKNOWLEDGE);
                MessageProducer messageProducer = session.createProducer(queue)) {
            TextMessage textMessage = session.createTextMessage();
            textMessage.setStringProperty("JMSXGroupID", groupId);
            // app selector
            textMessage.setStringProperty(Costanti.JMSMsgProperties.MSG_K_APP, Constants.SACERWS);
            textMessage.setStringProperty("tipoPayload", tipoPayload);
            ObjectMapper jsonMapper = new ObjectMapper();
            textMessage.setText(jsonMapper.writeValueAsString(objectToSerializeInJson));
            log.debug("JmsProducer [JSON] {}", textMessage.getText());
            messageProducer.send(textMessage);
            log.debug("JmsProducer messaggio inviato con groupId {}", groupId);
            tmpRispostaControlli.setrBoolean(true);
        } catch (JMSException ex) {
            tmpRispostaControlli.setCodErr("ERR");
            StringBuilder errorMessage = new StringBuilder();
            errorMessage
                    .append(String.format(
                            "Errore nell'invio del messaggio con groupId %s in coda: ", groupId))
                    .append(ex.getMessage());
            log.error(errorMessage.toString(), ex);
            tmpRispostaControlli.setDsErr(errorMessage.toString());
            tmpRispostaControlli.setrBoolean(false);

            // Gestione degli errori sulle close()
            for (Throwable suppressed : ex.getSuppressed()) {
                log.error("Errore (trappato) JMS durante la chiusura delle risorse: ", suppressed);
                errorMessage.append("\nErrore (trappato) JMS durante la chiusura delle risorse: ")
                        .append(suppressed.getMessage());
                tmpRispostaControlli.setDsErr(errorMessage.toString());
                tmpRispostaControlli.setrBoolean(false);
            }

        } catch (JsonProcessingException ex) {
            tmpRispostaControlli.setCodErr("ERR");
            tmpRispostaControlli
                    .setDsErr("Errore nella serializzazione in JSON del messaggio per la coda: "
                            + ex.getMessage());
            log.error("Errore nella serializzazione in JSON del messaggio per la coda: ", ex);
            tmpRispostaControlli.setrBoolean(false);
        }

        return tmpRispostaControlli;
    }
    // MAC#27513

    /**
     * Messa in coda degli elenchi da elaborare: in base al parametro
     * {@link ParametroApplDB#PRODUCER_BROKER_TYPE_ELENCHI_DA_ELAB} (JMS di default) il messaggio
     * viene inviato sulla coda JMS (raggruppato per groupId) oppure registrato su VRS_OUTBOX_EVENT
     * (Outbox Pattern, chiave Kafka = groupId).
     *
     * @param connectionFactory       connection factory JMS
     * @param queue                   coda JMS
     * @param objectToSerializeInJson payload
     * @param tipoPayload             tipo payload / tipo evento
     * @param groupId                 JMSXGroupID / AGGREGATEID
     *
     * @return esito dell'operazione
     */
    public RispostaControlli manageMessageGroupingCodaElenchiDaElab(
            ConnectionFactory connectionFactory, Queue queue, Object objectToSerializeInJson,
            String tipoPayload, String groupId) {
        if (isProducerBrokerKafka(ParametroApplDB.PRODUCER_BROKER_TYPE_ELENCHI_DA_ELAB)) {
            return manageMessageGroupingOutboxPattern(objectToSerializeInJson,
                    AGGREGATE_TYPE_ELENCHI_DA_ELAB, tipoPayload, groupId);
        }
        return manageMessageGroupingInFormatoJson(connectionFactory, queue,
                objectToSerializeInJson, tipoPayload, groupId);
    }

    /**
     * Outbox Pattern: registra l'evento su VRS_OUTBOX_EVENT nella transazione corrente; la
     * pubblicazione sul topic Kafka è demandata al JDBC Source Connector.
     *
     * @param objectToSerializeInJson payload (serializzato in JSON)
     * @param aggregateType           tipo aggregato (determina il topic)
     * @param tipoPayload             tipo evento
     * @param aggregateId             id aggregato (chiave del messaggio Kafka)
     *
     * @return esito dell'operazione
     */
    public RispostaControlli manageMessageGroupingOutboxPattern(Object objectToSerializeInJson,
            String aggregateType, String tipoPayload, String aggregateId) {
        RispostaControlli tmpRispostaControlli = new RispostaControlli();
        tmpRispostaControlli.setrBoolean(false);
        try {
            VrsOutboxEvent outboxEvent = new VrsOutboxEvent();
            outboxEvent.setAggregateType(aggregateType);
            outboxEvent.setAggregateId(aggregateId);
            outboxEvent.setType(tipoPayload);
            outboxEvent.setPayload(new ObjectMapper().writeValueAsString(objectToSerializeInJson));
            entityManager.persist(outboxEvent);
            entityManager.flush();
            log.debug("Outbox [JSON] {} registrato con aggregateId {}", outboxEvent.getPayload(),
                    aggregateId);
            tmpRispostaControlli.setrBoolean(true);
        } catch (JsonProcessingException ex) {
            tmpRispostaControlli.setCodErr("ERR");
            tmpRispostaControlli
                    .setDsErr("Errore nella serializzazione in JSON del messaggio per l'outbox: "
                            + ex.getMessage());
            log.error("Errore nella serializzazione in JSON del messaggio per l'outbox: ", ex);
        } catch (RuntimeException ex) {
            tmpRispostaControlli.setCodErr("ERR");
            tmpRispostaControlli.setDsErr(String.format(
                    "Errore nella registrazione dell'evento outbox con aggregateId %s: %s",
                    aggregateId, ex.getMessage()));
            log.error("Errore nella registrazione dell'evento outbox: ", ex);
        }
        return tmpRispostaControlli;
    }

    private boolean isProducerBrokerKafka(String nmParamApplic) {
        return BROKER_TYPE_KAFKA.equalsIgnoreCase(
                configurationHelper.getValoreParamApplicByApplicIfPresent(nmParamApplic));
    }

}

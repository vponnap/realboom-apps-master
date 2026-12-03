package com.railcab.train.persistence.mongo;

import com.railcab.train.account.persistence.mongo.IrctcAccountDocument;
import com.railcab.train.booking.persistence.mongo.TrainBookingDocument;
import com.railcab.train.cancellation.persistence.mongo.TrainCancellationDocument;
import com.railcab.train.commission.persistence.mongo.TrainClassCommissionDocument;
import com.railcab.train.persistence.AbstractTenancyScenarios;
import com.railcab.train.reportjob.persistence.mongo.ReportJobDocument;
import com.railcab.train.traveluser.persistence.mongo.TravelUserDocument;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

/** The organization scenarios on the MongoDB adapters (embedded MongoDB; collections are emptied first). */
@MongoPersistenceTest
class TenancyMongoTest extends AbstractTenancyScenarios {

    @Autowired
    private MongoTemplate mongo;

    @Override
    protected void reset() {
        for (Class<?> type : new Class<?>[] {TrainBookingDocument.class, TrainCancellationDocument.class,
                TravelUserDocument.class, IrctcAccountDocument.class, ReportJobDocument.class,
                TrainClassCommissionDocument.class}) {
            mongo.remove(new Query(), type);
        }
    }
}

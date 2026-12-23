package dev.prumo.release;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

class ReleaseRefreshJobTest {

    private final ReleaseCatalog catalog = mock(ReleaseCatalog.class);
    private final ReleaseRefreshJob job = new ReleaseRefreshJob(catalog);

    @Test
    void refreshesOnlyWhenTheCatalogSaysItIsTime() {
        when(catalog.refreshDue()).thenReturn(false);
        job.refreshWhenDue();
        verify(catalog, never()).refresh();

        when(catalog.refreshDue()).thenReturn(true);
        job.refreshWhenDue();
        verify(catalog).refresh();
    }
}

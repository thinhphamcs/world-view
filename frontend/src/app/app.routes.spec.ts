import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { routes } from './app.routes';
import { RouterTestingHarness } from '@angular/router/testing';

describe('routes', () => {
    beforeEach(async () => {
        await TestBed.configureTestingModule({
            providers: [provideRouter(routes), provideHttpClient(), provideHttpClientTesting()],
        }).compileComponents();
    });

    it('navigate_unknownUrl_redirectsToNpr', async () => {
        const harness = await RouterTestingHarness.create();
        await harness.navigateByUrl('/asdf');
        expect(TestBed.inject(Router).url).toBe('/news/npr');
    });
});

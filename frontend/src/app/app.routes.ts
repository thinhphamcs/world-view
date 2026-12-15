import { Routes } from '@angular/router';
import { NewsList } from './components/news-list/news-list';
import { ComingSoon } from './components/coming-soon/coming-soon';

export const routes: Routes = [
    {
        path: '',
        redirectTo: 'news/npr',
        pathMatch: 'full'
    },
    {
        path: 'news/npr',
        component: NewsList,
    },
    {
        path: 'soon',
        component: ComingSoon
    },
    {
        path: '**',
        redirectTo: 'news/npr'
    }
];
